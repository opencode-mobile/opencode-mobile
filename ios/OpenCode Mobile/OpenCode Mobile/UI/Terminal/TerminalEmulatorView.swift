import SwiftUI
import UIKit
import WebKit

/// Reads from the terminal page the `TerminalEmulatorView` it is passed to has loaded.
@MainActor
final class TerminalEmulatorController {
    fileprivate weak var webView: WKWebView?

    /// Everything in the terminal, scrollback included; empty before the page has loaded.
    func readText() async -> String {
        guard let webView else { return "" }
        let result = try? await webView.evaluateJavaScript("window.terminalText ? window.terminalText() : \"\"")
        return result as? String ?? ""
    }

    /// Pastes `text` as the terminal would: newlines become Enter, and the text is bracketed
    /// when the running program asked for bracketed paste. It reaches the shell through `onData`.
    func paste(_ text: String) {
        guard !text.isEmpty, let webView, let literal = terminalJsStringLiteral(text) else { return }
        webView.evaluateJavaScript("window.terminalPaste && window.terminalPaste(\(literal))", completionHandler: nil)
    }
}

/// `url` when it is an absolute http(s) URL with a host, the only links the terminal opens.
func terminalLinkURL(_ url: String) -> URL? {
    guard let components = URLComponents(string: url.trimmingCharacters(in: .whitespaces)),
          let scheme = components.scheme?.lowercased(),
          scheme == "http" || scheme == "https",
          let host = components.host, !host.isEmpty
    else { return nil }
    return components.url
}

struct TerminalEmulatorView: UIViewRepresentable {
    let viewModel: TerminalViewModel
    let backgroundHex: String
    let foregroundHex: String
    var controller: TerminalEmulatorController? = nil
    let onData: (String) -> Void
    let onResize: (Int, Int) -> Void
    var onOpenLink: (URL) -> Void = { _ in }

    func makeCoordinator() -> Coordinator {
        Coordinator(viewModel: viewModel, backgroundHex: backgroundHex, foregroundHex: foregroundHex)
    }

    func makeUIView(context: Context) -> WKWebView {
        let userContent = WKUserContentController()
        userContent.add(context.coordinator, name: "terminal")
        let config = WKWebViewConfiguration()
        config.userContentController = userContent
        config.defaultWebpagePreferences.allowsContentJavaScript = true
        config.preferences.javaScriptCanOpenWindowsAutomatically = false
        config.preferences.setValue(false, forKey: "allowFileAccessFromFileURLs")
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = UIColor(Color(hex: backgroundHex))
        webView.scrollView.backgroundColor = UIColor(Color(hex: backgroundHex))
        webView.scrollView.isScrollEnabled = false
        webView.scrollView.bounces = false
        webView.navigationDelegate = context.coordinator
        context.coordinator.webView = webView
        context.coordinator.onData = onData
        context.coordinator.onResize = onResize
        context.coordinator.onOpenLink = onOpenLink
        controller?.webView = webView
        viewModel.attachOutput { [weak coordinator = context.coordinator] text in
            coordinator?.write(text)
        }
        if let indexURL = terminalIndexURL() {
            webView.loadFileURL(indexURL, allowingReadAccessTo: indexURL.deletingLastPathComponent())
        }
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        context.coordinator.backgroundHex = backgroundHex
        context.coordinator.foregroundHex = foregroundHex
        context.coordinator.onData = onData
        context.coordinator.onResize = onResize
        context.coordinator.onOpenLink = onOpenLink
        controller?.webView = uiView
        context.coordinator.fontSize = Self.baseFontSize * context.environment.openCodeTextScale
        uiView.backgroundColor = UIColor(Color(hex: backgroundHex))
        uiView.scrollView.backgroundColor = UIColor(Color(hex: backgroundHex))
        if context.coordinator.pageReady {
            context.coordinator.applyTheme()
            context.coordinator.applyFontSize()
            context.coordinator.fit()
        }
    }

    /// xterm.js font size in CSS px at the Default Code text size; the page starts at it too.
    static let baseFontSize: CGFloat = 12

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        coordinator.viewModel.detachOutput()
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: "terminal")
    }

    final class Coordinator: NSObject, WKScriptMessageHandler, WKNavigationDelegate {
        let viewModel: TerminalViewModel
        var backgroundHex: String
        var foregroundHex: String
        var onData: (String) -> Void = { _ in }
        var onResize: (Int, Int) -> Void = { _, _ in }
        var onOpenLink: (URL) -> Void = { _ in }
        weak var webView: WKWebView?
        var pageReady = false
        /// Code text size (#1044) in CSS px.
        var fontSize: CGFloat = TerminalEmulatorView.baseFontSize
        private var appliedFontSize: CGFloat = TerminalEmulatorView.baseFontSize
        private var pending: [String] = []

        init(viewModel: TerminalViewModel, backgroundHex: String, foregroundHex: String) {
            self.viewModel = viewModel
            self.backgroundHex = backgroundHex
            self.foregroundHex = foregroundHex
        }

        func write(_ text: String) {
            if pageReady {
                evaluateWrite(text)
            } else {
                pending.append(text)
            }
        }

        func applyTheme() {
            let theme: [String: String] = [
                "background": backgroundHex,
                "foreground": foregroundHex,
                "cursor": foregroundHex,
            ]
            guard let data = try? JSONSerialization.data(withJSONObject: theme),
                  let json = String(data: data, encoding: .utf8)
            else { return }
            webView?.evaluateJavaScript("window.terminalSetTheme(\(json))", completionHandler: nil)
        }

        func applyFontSize() {
            guard appliedFontSize != fontSize else { return }
            appliedFontSize = fontSize
            let rounded = (fontSize * 2).rounded() / 2
            webView?.evaluateJavaScript("window.terminalSetFontSize && window.terminalSetFontSize(\(rounded))", completionHandler: nil)
        }

        func fit() {
            webView?.evaluateJavaScript("window.terminalFit()", completionHandler: nil)
        }

        func userContentController(
            _ userContentController: WKUserContentController,
            didReceive message: WKScriptMessage
        ) {
            let body: [String: Any]
            if let object = message.body as? [String: Any] {
                body = object
            } else if let text = message.body as? String,
                      let data = text.data(using: .utf8),
                      let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
            {
                body = object
            } else {
                return
            }
            switch body["type"] as? String {
            case "ready":
                pageReady = true
                applyTheme()
                appliedFontSize = TerminalEmulatorView.baseFontSize
                applyFontSize()
                pending.forEach(evaluateWrite)
                pending.removeAll()
                fit()
            case "data":
                if let text = body["data"] as? String {
                    onData(text)
                }
            case "resize":
                onResize(intValue(body["cols"]), intValue(body["rows"]))
            case "link":
                if let raw = body["url"] as? String, let url = terminalLinkURL(raw) {
                    onOpenLink(url)
                }
            default:
                break
            }
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            if navigationAction.navigationType == .other {
                decisionHandler(.allow)
                return
            }
            decisionHandler(.cancel)
        }

        private func evaluateWrite(_ text: String) {
            guard let encoded = terminalJsStringLiteral(text) else { return }
            webView?.evaluateJavaScript("window.terminalWrite(\(encoded))", completionHandler: nil)
        }

        private func intValue(_ raw: Any?) -> Int {
            if let value = raw as? Int { return value }
            if let number = raw as? NSNumber { return number.intValue }
            return 0
        }
    }
}

func terminalJsStringLiteral(_ text: String) -> String? {
    guard let data = try? JSONSerialization.data(withJSONObject: text, options: [.fragmentsAllowed]),
          let encoded = String(data: data, encoding: .utf8)
    else { return nil }
    return encoded
}

private func terminalIndexURL() -> URL? {
    Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "Web")
        ?? Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "UI/Terminal/Web")
        ?? Bundle.main.url(forResource: "index", withExtension: "html")
}
