import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

/// What VoiceOver reads for the parts of the month the library draws: that of a `range`, and that of a `date` in a theme where the
/// system's cannot be read.
public struct DSDateAndTimePickerWords {
    let previousMonth, nextMonth, month, year, today, expanded, collapsed: String

    /// `month` and `year` name the wheels, `today` follows the date of today, and `expanded` or `collapsed` the name of the
    /// month, which opens the wheels.
    public init(previousMonth: String, nextMonth: String, month: String, year: String, today: String, expanded: String, collapsed: String) {
        self.previousMonth = previousMonth
        self.nextMonth = nextMonth
        self.month = month
        self.year = year
        self.today = today
        self.expanded = expanded
        self.collapsed = collapsed
    }
}

/// Picks a day, a time, both, or the days from one to another. It stands in the page; in a form, a Select or a List Item
/// opens it in a Bottom Sheet.
///
/// A day and a time are the system's own `DatePicker`, which takes only some of the style: its colour, the family of its
/// font, and nothing about the shape of a day, `today` or an outline. The month is drawn here instead for a `range`, which the
/// system has no picker for, and in a theme where no colour can be read in all that the system uses its one tint for.
public struct DSDateAndTimePicker: View {
    public enum Kind: String, CaseIterable, Sendable { case date, time, dateTime, range }

    private let kind: Kind
    @Binding private var value: DSDay
    @Binding private var end: DSDay?
    @Binding private var time: DSTime
    private let min, max, today: DSDay?
    private let minuteStep: Int
    private let locale: Locale?
    private let label: String
    private let words: DSDateAndTimePickerWords?
    @Environment(\.dsTheme) private var theme
    @Environment(\.locale) private var pageLocale
    @Environment(\.isEnabled) private var isEnabled

    /// A `date`, a `time` or a `dateTime`.
    ///
    /// - Parameters:
    ///   - min: The first day that can be chosen, and `max` the last.
    ///   - minuteStep: Has to divide an hour evenly.
    ///   - locale: Says how days, months and hours are written and when a week begins. That of the page when it is nil.
    ///   - words: For the month the library draws in some themes. Without them the system's names of the months and of today are
    ///     read, and nothing says whether the wheels for month and year are open.
    public init(
        value: Binding<DSDay> = .constant(DSDay(year: 2000, month: 1, day: 1)), time: Binding<DSTime> = .constant(DSTime(hour: 0, minute: 0)), kind: Kind = .date,
        min: DSDay? = nil, max: DSDay? = nil, minuteStep: Int = 1, locale: Locale? = nil, accessibilityLabel: String,
        words: DSDateAndTimePickerWords? = nil
    ) {
        self.init(kind, value, .constant(nil), time, min, max, nil, minuteStep, locale, accessibilityLabel, words)
    }

    /// The days from `value` to `end`. While `end` is nil, the next tap on a later day sets it.
    public init(
        value: Binding<DSDay>, end: Binding<DSDay?>, min: DSDay? = nil, max: DSDay? = nil, today: DSDay? = nil, locale: Locale? = nil,
        accessibilityLabel: String, words: DSDateAndTimePickerWords
    ) {
        self.init(.range, value, end, .constant(DSTime(hour: 0, minute: 0)), min, max, today, 1, locale, accessibilityLabel, words)
    }

    private init(
        _ kind: Kind, _ value: Binding<DSDay>, _ end: Binding<DSDay?>, _ time: Binding<DSTime>, _ min: DSDay?, _ max: DSDay?, _ today: DSDay?,
        _ minuteStep: Int, _ locale: Locale?, _ label: String, _ words: DSDateAndTimePickerWords?
    ) {
        self.kind = kind
        _value = value
        _end = end
        _time = time
        self.min = min
        self.max = max
        self.today = today
        self.minuteStep = minuteStep
        self.locale = locale
        self.label = label
        self.words = words
    }

    public var body: some View {
        let locale = locale ?? pageLocale
        Group {
            if kind == .range {
                DSMonth(value: $value, end: $end, isRange: true, limits: DSDayLimits(min: min, max: max), today: today, locale: locale, label: label, words: words)
            } else {
                VStack(spacing: theme.space.lg) {
                    if kind != .time { day(locale) }
                    if kind != .date { DSTimeWheel(time: $time, minuteStep: minuteStep, locale: locale, label: label) }
                }
            }
        }
        .frame(maxWidth: theme.size.touch * 9)
        .dsDimsWhenDisabled()
        // The system's picker keeps its month and its wheels adjustable for VoiceOver while it is disabled.
        .dsHidesContent(!isEnabled)
        .background {
            if !isEnabled { Color.clear.accessibilityElement().accessibilityLabel(label).accessibilityValue(spoken(locale)) }
        }
    }

    /// The value in words, for the one element of a disabled picker.
    func spoken(_ locale: Locale) -> String {
        let calendar = DSDay.calendar(locale)
        func day(_ day: DSDay) -> String { day.formatted(locale) { $0.day().month(.wide).year() } }
        let hour = DSTimeWheel.date(time).formatted(Date.FormatStyle(date: .omitted, time: .shortened, locale: locale, calendar: calendar, timeZone: .gmt))
        switch kind {
        case .date: return day(value)
        case .time: return hour
        case .dateTime: return "\(day(value)), \(hour)"
        case .range:
            guard let end, end > value else { return day(value) }
            return (value.date ..< end.date).formatted(Date.IntervalFormatStyle(locale: locale, calendar: calendar, timeZone: .gmt).day().month(.wide).year())
        }
    }

    @ViewBuilder private func day(_ locale: Locale) -> some View {
        if let tint = theme.calendarTint(theme.component("dateTimePicker").tone("color")) {
            systemDay(locale, tint)
        } else {
            DSMonth(value: $value, end: .constant(nil), isRange: false, limits: DSDayLimits(min: min, max: max), today: .now, locale: locale, label: label, words: words)
        }
    }

    private func systemDay(_ locale: Locale, _ tint: DSColorRole) -> some View {
        let style = theme.component("dateTimePicker"), days = (min?.date ?? .distantPast) ... (max?.date ?? .distantFuture)
        return DatePicker(label, selection: Binding { value.date } set: { value = DSDay($0) }, in: days, displayedComponents: .date)
            .datePickerStyle(.graphical)
            .dsSystemTextSize()
            .labelsHidden()
            .fontDesign(style.text("titleText").design)
            .tint(theme.marks[tint])
            .environment(\.calendar, DSDay.calendar(locale))
            .environment(\.locale, locale)
            .environment(\.timeZone, .gmt)
    }
}

// MARK: Time

/// The system's wheels. SwiftUI's own have no steps of several minutes.
private struct DSTimeWheel: View {
    @Binding var time: DSTime
    let minuteStep: Int
    let locale: Locale
    let label: String

    var body: some View {
        #if canImport(UIKit)
            Wheel(time: $time, minuteStep: minuteStep, locale: locale, label: label).frame(maxWidth: .infinity)
        #else
            DatePicker(label, selection: Binding { Self.date(time) } set: { time = Self.time($0) }, displayedComponents: .hourAndMinute)
                .labelsHidden().environment(\.locale, locale).environment(\.timeZone, .gmt)
        #endif
    }

    static func date(_ time: DSTime) -> Date {
        DSDay.calendar.date(from: DateComponents(year: 2000, month: 1, day: 1, hour: time.hour, minute: time.minute)) ?? .distantPast
    }

    static func time(_ date: Date) -> DSTime {
        let parts = DSDay.calendar.dateComponents([.hour, .minute], from: date)
        return DSTime(hour: parts.hour ?? 0, minute: parts.minute ?? 0)
    }

    #if canImport(UIKit)
        private struct Wheel: UIViewRepresentable {
            @Binding var time: DSTime
            let minuteStep: Int
            let locale: Locale
            let label: String

            func makeCoordinator() -> Coordinator { Coordinator(time: $time) }

            func makeUIView(context: Context) -> UIDatePicker {
                let picker = UIDatePicker()
                picker.datePickerMode = .time
                picker.preferredDatePickerStyle = .wheels
                picker.timeZone = .gmt
                picker.addTarget(context.coordinator, action: #selector(Coordinator.changed), for: .valueChanged)
                picker.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
                return picker
            }

            func updateUIView(_ picker: UIDatePicker, context: Context) {
                context.coordinator.time = $time
                picker.locale = locale
                picker.minuteInterval = minuteStep
                picker.accessibilityLabel = label
                picker.isEnabled = context.environment.isEnabled
                let date = DSTimeWheel.date(time)
                if picker.date != date { picker.setDate(date, animated: false) }
            }

            func sizeThatFits(_ proposal: ProposedViewSize, uiView: UIDatePicker, context _: Context) -> CGSize? {
                let own = uiView.intrinsicContentSize
                return CGSize(width: proposal.width.map { $0.isFinite ? $0 : own.width } ?? own.width, height: own.height)
            }

            @MainActor final class Coordinator: NSObject {
                var time: Binding<DSTime>

                init(time: Binding<DSTime>) { self.time = time }

                @objc func changed(_ picker: UIDatePicker) { time.wrappedValue = DSTimeWheel.time(picker.date) }
            }
        }
    #endif
}

// MARK: Range

/// The days that can be chosen.
struct DSDayLimits {
    let min, max: DSDay?

    func allows(_ day: DSDay) -> Bool { min.map { day >= $0 } ?? true && max.map { day <= $0 } ?? true }
    func held(_ day: DSDay) -> DSDay { if let min, day < min { min } else if let max, day > max { max } else { day } }
    /// Whether a month has a day to choose.
    func allowsMonth(of day: DSDay) -> Bool { min.map { day.lastOfMonth >= $0 } ?? true && max.map { day.firstOfMonth <= $0 } ?? true }

    /// From `min` to `max`, or a hundred before today and fifty after, and always the year of the value.
    func years(value: DSDay, today: DSDay?) -> ClosedRange<Int> {
        let now = (today ?? value).year
        return Swift.min(value.year, min?.year ?? now - 100) ... Swift.max(value.year, max?.year ?? now + 50)
    }
}

enum DSDayRange {
    /// The first day, then the last. A tap before the first, or once both are there, begins again.
    static func tapping(_ day: DSDay, value: DSDay, end: DSDay?) -> (value: DSDay, end: DSDay?) {
        end == nil && day >= value ? (value, day) : (day, nil)
    }

    enum Part { case start, middle, end }

    static func part(_ day: DSDay, value: DSDay, end: DSDay?) -> Part? {
        guard let end, value < end, day >= value, day <= end else { return nil }
        return day == value ? .start : day == end ? .end : .middle
    }
}

/// The month as the library draws it, for one day or for a range.
private struct DSMonth: View {
    @Binding var value: DSDay
    @Binding var end: DSDay?
    let isRange: Bool
    let limits: DSDayLimits
    let today: DSDay?
    let locale: Locale
    let label: String
    let words: DSDateAndTimePickerWords?
    /// The first day of the month that is shown.
    @State private var month: DSDay
    /// The day the keyboard is on.
    @State private var cursor: DSDay?
    /// Whether the wheels stand in the place of the days.
    @State private var isChoosing = false
    @State private var hasAccessFocus = false
    @FocusState private var hasFocus: Bool
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    init(
        value: Binding<DSDay>, end: Binding<DSDay?>, isRange: Bool, limits: DSDayLimits, today: DSDay?, locale: Locale, label: String,
        words: DSDateAndTimePickerWords?
    ) {
        _value = value
        _end = end
        self.isRange = isRange
        self.limits = limits
        self.today = today
        self.locale = locale
        self.label = label
        self.words = words
        _month = State(initialValue: value.wrappedValue.firstOfMonth)
    }

    var body: some View {
        VStack(spacing: theme.space.xs) {
            head
            ZStack {
                grid.opacity(isChoosing ? 0 : 1).dsBusy(isChoosing).dsHidesContent(isChoosing)
                if isChoosing { wheels }
            }
        }
        .dsKeys([DSKey(.escape) { isChoosing = false }], isOn: isChoosing)
        .onChange(of: value) {
            // One day that the app sets is shown, as the system does it.
            guard !isRange, !value.isInMonth(of: month) else { return }
            cursor = nil
            show(value, isSaid: false)
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private var title: String { title(month) }

    private func title(_ month: DSDay) -> String {
        let name = month.formatted(locale) { $0.month(.wide).year() }
        return name.prefix(1).uppercased(with: locale) + name.dropFirst()
    }

    /// The name of the month over the arrows where both have no room on a line.
    private var head: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: theme.space.sm) {
                name.frame(maxWidth: .infinity, alignment: .leading)
                arrows
            }
            VStack(spacing: 0) {
                name.frame(maxWidth: .infinity, alignment: .leading)
                arrows.frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
    }

    private var name: some View {
        Button { isChoosing.toggle() } label: {
            HStack(spacing: theme.space.xs) {
                DSWords(title, theme.component("dateTimePicker").text("titleText")).multilineTextAlignment(.leading)
                DSIcon(.chevronDown, size: .small, tone: .muted).rotationEffect(.degrees(isChoosing ? 180 : 0)).dsAnimates(.standard, value: isChoosing)
            }
            .frame(minHeight: theme.size.touch)
        }
        .buttonStyle(.dsPressable(DSBox(.plain(theme.colors.text), radius: theme.shape.xs)))
        .accessibilityValue((isChoosing ? words?.expanded : words?.collapsed) ?? "")
    }

    private var arrows: some View {
        HStack(spacing: theme.space.sm) {
            turn(.chevronLeft, words?.previousMonth, by: -1)
            turn(.chevronRight, words?.nextMonth, by: 1)
        }
        .opacity(isChoosing ? 0 : 1)
        .dsBusy(isChoosing)
        .dsHidesContent(isChoosing)
    }

    private func turn(_ glyph: DSGlyph, _ label: String?, by months: Int) -> some View {
        DSIconButton(glyph, accessibilityLabel: label ?? title(month.adding(months: months)), emphasis: .tertiary, size: .compact) { show(month.adding(months: months)) }
            .disabled(!limits.allowsMonth(of: month.adding(months: months)))
    }

    private func show(_ day: DSDay, isSaid: Bool = true) {
        guard !day.isInMonth(of: month) else { return }
        month = day.firstOfMonth
        if isSaid { AccessibilityNotification.Announcement(title).post() }
    }

    // MARK: Days

    private var grid: some View {
        DSMonthGrid(
            month: month, value: value, end: end, limits: limits, today: today, cursor: hasFocus ? cursor ?? start : nil, locale: locale, todayLabel: words?.today ?? DSDay.today(locale),
            style: theme.type.body, choose: choose
        )
        .dsKeyStop($hasFocus, action: press)
        .dsTicks("dateTimePicker", changes)
    }

    /// Where the keyboard comes in: on the chosen day, today, or the first day of the month that can be chosen.
    private var start: DSDay {
        [cursor, value, today].compactMap(\.self).first { $0.isInMonth(of: month) && limits.allows($0) } ?? limits.held(month)
    }

    private func choose(_ day: DSDay) {
        guard limits.allows(day) else { return }
        let old = (value, end), new = isRange ? DSDayRange.tapping(day, value: value, end: end) : (day, nil)
        (value, end) = new
        if old != new { changes += 1 }
        cursor = day
    }

    private func press(_ press: KeyPress) -> KeyPress.Result {
        guard press.modifiers.isDisjoint(with: [.command, .control, .option]) else { return .ignored }
        let day = start, side = layoutDirection == .rightToLeft ? -1 : 1, place = day.placeInWeek(locale), months = press.modifiers.contains(.shift) ? 12 : 1
        let to: DSDay
        switch press.key {
        case .rightArrow: to = day.adding(days: side)
        case .leftArrow: to = day.adding(days: -side)
        case .downArrow: to = day.adding(days: 7)
        case .upArrow: to = day.adding(days: -7)
        case .home: to = day.adding(days: -place)
        case .end: to = day.adding(days: 6 - place)
        case .pageDown: to = day.adding(months: months)
        case .pageUp: to = day.adding(months: -months)
        case .return, .space:
            choose(day)
            return .handled
        default: return .ignored
        }
        let held = limits.held(to)
        cursor = held
        show(held)
        return .handled
    }

    // MARK: Wheels

    /// They change the month that is shown and never the value.
    private var wheels: some View {
        let years = Array(limits.years(value: value, today: today))
        let month = DSPicker(options: (1 ... 12).map { number in
            DSPickerOption(number, label: DSDay(year: 2025, month: number, day: 1).formatted(locale) { $0.month(.wide) })
        }, selection: Binding { self.month.month } set: { go(to: $0, self.month.year) }, kind: .wheel, accessibilityLabel: words?.month ?? label)
        let year = DSPicker(options: years.map { number in
            DSPickerOption(number, label: DSDay(year: number, month: 1, day: 1).formatted(locale) { $0.year() })
        }, selection: Binding { self.month.year } set: { go(to: self.month.month, $0) }, kind: .wheel, accessibilityLabel: words?.year ?? label)
        return HStack(spacing: theme.space.xs) {
            if DSMonth.hasYearFirst(locale) {
                year
                month
            } else {
                month
                year
            }
        }
        .environment(\.dsHasWheelBeside, true)
        .onKeyPress(.return) {
            close()
            return .handled
        }
        .dsKeyboardFocus { hasAccessFocus = $0 }
        .dsKeys([DSKey(.return, action: close)], isOn: hasAccessFocus)
    }

    private func close() {
        isChoosing = false
        hasFocus = true
    }

    /// Where a month has no day to choose, to the nearest that has.
    private func go(to month: Int?, _ year: Int?) {
        guard let month, let year else { return }
        let first = DSDay(year: year, month: month, day: 1)
        show(limits.allowsMonth(of: first) ? first : limits.held(first), isSaid: false)
    }

    private static func hasYearFirst(_ locale: Locale) -> Bool {
        let format = DateFormatter.dateFormat(fromTemplate: "yMMMM", options: 0, locale: locale) ?? ""
        guard let year = format.firstIndex(of: "y"), let month = format.firstIndex(where: { "ML".contains($0) }) else { return false }
        return year < month
    }
}

/// Six weeks of seven days.
private struct DSMonthGrid: View {
    let month, value: DSDay
    let end: DSDay?
    let limits: DSDayLimits
    let today, cursor: DSDay?
    let locale: Locale
    let todayLabel: String
    let choose: (DSDay) -> Void
    /// The height of a line of `body`.
    @DSScaledMetric private var fullLine: CGFloat
    @State private var width: CGFloat = 0
    /// Of two digits, at the size of the text.
    @State private var number: CGFloat = 0
    /// Of the widest weekday, at the size of the text.
    @State private var weekday: CGFloat = 0
    @Environment(\.dsTheme) private var theme

    private enum Selection: String, CaseIterable { case fill, outline }
    private enum Today: String, CaseIterable { case text, outline, dot }
    private enum RangeFill: String, CaseIterable { case accentSoft, sunken }

    init(
        month: DSDay, value: DSDay, end: DSDay?, limits: DSDayLimits, today: DSDay?, cursor: DSDay?, locale: Locale, todayLabel: String, style: DSTextStyle,
        choose: @escaping (DSDay) -> Void
    ) {
        self.month = month
        self.value = value
        self.end = end
        self.limits = limits
        self.today = today
        self.cursor = cursor
        self.locale = locale
        self.todayLabel = todayLabel
        self.choose = choose
        _fullLine = DSScaledMetric(wrappedValue: style.lineHeight, relativeTo: style.reference)
    }

    var body: some View {
        let first = month.adding(days: -month.placeInWeek(locale))
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                ForEach(0 ..< 7, id: \.self) { index in
                    let day = first.adding(days: index)
                    Text(day.formatted(locale) { $0.weekday(.narrow) }).dsTextStyle(theme.type.labelSmall)
                        .lineLimit(1).fixedSize()
                        .foregroundStyle(theme.colors.textMuted)
                        .frame(maxWidth: .infinity)
                        .accessibilityLabel(day.formatted(locale) { $0.weekday(.wide) })
                }
            }
            .environment(\.dsTextFit, DSMonthFit.scale(number: weekday, column: column, pad: theme.space.xs))
            .padding(.vertical, theme.space.xs)
            ForEach(0 ..< 6, id: \.self) { week in
                HStack(spacing: 0) {
                    ForEach(0 ..< 7, id: \.self) { index in
                        let day = first.adding(days: week * 7 + index)
                        if day.isInMonth(of: month) { self.day(day).environment(\.dsTextFit, fit) } else { Color.clear.frame(height: height).accessibilityHidden(true) }
                    }
                }
            }
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .background {
            // Every number of two digits is as wide.
            Text(28.formatted(.number.locale(locale).grouping(.never))).dsTextStyle(theme.type.body).fontWeight(.bold).monospacedDigit().fixedSize().hidden()
                .accessibilityHidden(true)
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { number = $0 }
            ZStack {
                ForEach(0 ..< 7, id: \.self) { index in
                    Text(first.adding(days: index).formatted(locale) { $0.weekday(.narrow) }).dsTextStyle(theme.type.labelSmall).fixedSize()
                }
            }
            .hidden().accessibilityHidden(true)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { weekday = $0 }
        }
    }

    private var column: CGFloat { width / 7 }
    private var fit: CGFloat { DSMonthFit.scale(number: number, column: column, pad: theme.space.xs) }
    private var line: CGFloat { fullLine * fit }
    private var height: CGFloat { max(theme.size.touch, line + theme.space.sm) }
    /// Of the shape of a day: as big as the digits need.
    private var side: CGFloat { min(height, max(theme.size.controlMd, line + theme.space.xs)) }

    private func day(_ day: DSDay) -> some View {
        let style = theme.component("dateTimePicker"), isChosen = day == value || day == end, isToday = day == today
        let tone = style.tone("color"), part = DSDayRange.part(day, value: value, end: end), mark = isToday && !isChosen
        let fills = isChosen && style.option("selection", as: Selection.self) == .fill, look = style.option("today", as: Today.self)
        let isSoft = style.option("rangeFill", as: RangeFill.self) == .accentSoft
        // On the soft band everything has the band's own ink.
        let band = part == .middle && isSoft ? theme.colors.onAccentSoft : nil
        let strong = band ?? theme.content(theme.ink(tone, .word, on: theme.withNeutralFill(theme.everyGround)), .word)
        let color = fills ? theme.onSolid(tone) : mark && look == .text ? strong : band ?? theme.colors.text
        let border: (Color, CGFloat)? = isChosen && !fills ? (strong, theme.stroke.thick) : mark && look == .outline ? (band ?? theme.colors.borderControl, theme.stroke.thin) : nil
        let fill = DSFillStyle(background: fills ? theme.solid(tone) : nil, content: color, border: border?.0, borderWidth: border?.1 ?? 0)
        return Button { choose(day) } label: {
            Text(day.day.formatted(.number.locale(locale).grouping(.never)))
                .dsTextStyle(theme.type.body)
                .fontWeight(mark && look == .text ? .bold : nil)
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.5)
                // Two ends of a range beside each other stay two shapes.
                .frame(maxWidth: width > 0 ? min(side, column - theme.space.xxs) : side, minHeight: side, maxHeight: side)
                .overlay(alignment: .bottom) {
                    if isToday, look == .dot { Circle().frame(width: theme.space.xs, height: theme.space.xs).padding(.bottom, theme.space.xs).accessibilityHidden(true) }
                }
        }
        .buttonStyle(DSDayStyle(box: DSBox(fill, radius: style.radius("radius")), hasFocus: day == cursor, height: height))
        .disabled(!limits.allows(day))
        .accessibilityLabel(day.formatted(locale) { $0.weekday(.wide).day().month(.wide).year() })
        .accessibilityValue(isToday ? todayLabel : "")
        .accessibilityAddTraits(isChosen || part != nil ? .isSelected : [])
        // After the words, which it would get as well.
        .background {
            if let part {
                HStack(spacing: 0) {
                    (part == .start ? .clear : isSoft ? theme.colors.accentSoft : theme.colors.surfaceSunken)
                    (part == .end ? .clear : isSoft ? theme.colors.accentSoft : theme.colors.surfaceSunken)
                }
                .frame(height: side)
                .accessibilityHidden(true)
            }
        }
    }
}

/// The numbers of a month grow with the text until one of two digits, with `pad` at both sides, fills its column.
enum DSMonthFit {
    static func scale(number: CGFloat, column: CGFloat, pad: CGFloat) -> CGFloat {
        guard number > 0, column > pad * 2 else { return 1 }
        return min(1, (column - pad * 2) / number)
    }
}

/// The press and the ring belong to the shape of a day, and the target is as wide as its column.
private struct DSDayStyle: ButtonStyle {
    let box: DSBox
    let hasFocus: Bool
    let height: CGFloat

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { isPressed in
            configuration.label
                .modifier(DSBoxModifier(box: box, isPressed: isPressed))
                .modifier(DSDayRing(radius: box.radius, isOn: hasFocus))
                .frame(maxWidth: .infinity, minHeight: height)
                .dsShowsItself(hasFocus)
                .contentShape(Rectangle())
                .dsDimsWhenDisabled()
        }
    }
}

private struct DSDayRing: ViewModifier {
    let radius: CGFloat
    let isOn: Bool
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content.overlay {
            if isOn {
                dsShape(radius).strokeBorder(theme.component("focusRing").color("color"), lineWidth: theme.state.focusWidth)
                    .padding(-theme.state.focusWidth - theme.stroke.thin)
                    .allowsHitTesting(false).accessibilityHidden(true)
            }
        }
    }
}
