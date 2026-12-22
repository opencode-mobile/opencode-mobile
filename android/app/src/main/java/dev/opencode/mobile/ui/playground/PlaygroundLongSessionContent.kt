package dev.opencode.mobile.ui.playground

import dev.opencode.mobile.domain.session.FileDiff
import dev.opencode.mobile.domain.session.FileDiffStatus
import dev.opencode.mobile.domain.session.VcsFileStatus

/**
 * Made-up text for L1 Long session ([PlaygroundScenarios.longSession]): a dark mode for the fake
 * `acme-web` storefront. iOS's `PlaygroundLongSessionContent` holds the same text.
 */
@Suppress("MaxLineLength")
object PlaygroundLongSessionContent {
    // region Turn 1: the theme

    const val PROMPT =
        "Add a dark mode to the storefront. Follow the system setting, keep a manual toggle in the header, " +
            "and send me screenshots of both themes when you're done. The mockup for the toggle is attached."

    const val REASONING =
        "The storefront styles come from three places: the design tokens in `src/theme/tokens.ts`, the Tailwind " +
            "config that maps them to classes, and a handful of components that still hard-code hex values. A dark mode " +
            "that follows the system needs the tokens to switch on a `data-theme` attribute, not on a class every " +
            "component has to know about. Then a small provider can read `prefers-color-scheme`, remember a manual " +
            "choice in local storage, and set the attribute on `<html>`. It has to happen before the first paint, or " +
            "the page flashes white before it turns dark, so an inline script in `index.html` should set it too. The " +
            "toggle in the header only talks to the provider. Before I touch anything I should see how the tokens are " +
            "consumed and find every hard-coded colour, so I know how big the cleanup is."

    const val PLAN =
        "I'll map how colours flow through the app first, then build the theme in three layers: **tokens**, a " +
            "**provider**, and the **toggle**. The hard-coded colours come last, once the theme itself works. Here's " +
            "the plan I'm working to:"

    val todoItems =
        listOf(
            "Map colour tokens and hard-coded colours",
            "Add dark values to the design tokens",
            "Add a ThemeProvider that follows the system",
            "Put a theme toggle in the header",
            "Typecheck, test and take screenshots",
            "Clean up hard-coded colours across pages",
        )

    val sourceFiles =
        listOf(
            "src/theme/tokens.ts",
            "src/theme/global.css",
            "src/components/Header.tsx",
            "src/components/Header.module.css",
            "src/components/ProductCard.tsx",
            "src/components/ProductCard.module.css",
            "src/components/Footer.tsx",
            "src/pages/Product.tsx",
            "src/pages/Search.tsx",
            "src/pages/Account.tsx",
            "src/checkout/CardForm.tsx",
            "src/checkout/CardForm.module.css",
            "src/checkout/Summary.tsx",
            "src/main.tsx",
        )

    val tokenMatches =
        listOf(
            "src/theme/global.css:3:  --color-background: #fafafa;",
            "src/theme/global.css:4:  --color-surface: #ffffff;",
            "src/theme/global.css:5:  --color-border: #e4e4e7;",
            "src/theme/global.css:6:  --color-strong: #18181b;",
            "src/theme/global.css:7:  --color-muted: #71717a;",
            "src/theme/global.css:8:  --color-accent: #0d9488;",
            "tailwind.config.ts:9:        surface: \"var(--color-surface)\",",
            "tailwind.config.ts:10:        strong: \"var(--color-strong)\",",
        )

    val hexMatches =
        listOf(
            "src/components/ProductCard.module.css:12:  background: #ffffff;",
            "src/components/ProductCard.module.css:27:  color: #52525b;",
            "src/components/Footer.tsx:18:      <p style={{ color: \"#71717a\" }}>",
            "src/pages/Product.tsx:44:        borderColor: \"#e4e4e7\",",
            "src/pages/Search.tsx:31:  const highlight = \"#fef08a\"",
            "src/pages/Account.tsx:58:          background: \"#f4f4f5\",",
            "src/checkout/CardForm.module.css:4:  background: #fff;",
            "src/checkout/CardForm.module.css:9:  color: #a1a1aa;",
            "src/checkout/Summary.tsx:22:      <hr style={{ borderColor: \"#e4e4e7\" }} />",
        )

    val tokensFile =
        listOf(
            "export const colors = {",
            "  background: \"#fafafa\",",
            "  surface: \"#ffffff\",",
            "  border: \"#e4e4e7\",",
            "  strong: \"#18181b\",",
            "  muted: \"#71717a\",",
            "  accent: \"#0d9488\",",
            "}",
            "",
            "export const radius = { small: 6, medium: 12, large: 20 }",
            "export const space = [0, 4, 8, 12, 16, 24, 32, 48]",
        )

    val tailwindFile =
        listOf(
            "import type { Config } from \"tailwindcss\"",
            "",
            "export default {",
            "  content: [\"./index.html\", \"./src/**/*.{ts,tsx}\"],",
            "  theme: {",
            "    extend: {",
            "      colors: {",
            "        background: \"var(--color-background)\",",
            "        surface: \"var(--color-surface)\",",
            "        strong: \"var(--color-strong)\",",
            "        muted: \"var(--color-muted)\",",
            "        accent: \"var(--color-accent)\",",
            "      },",
            "    },",
            "  },",
            "} satisfies Config",
        )

    val headerFile =
        listOf(
            "import { Link } from \"react-router-dom\"",
            "import { CartButton } from \"./CartButton\"",
            "import styles from \"./Header.module.css\"",
            "",
            "export function Header() {",
            "  return (",
            "    <header className={styles.header}>",
            "      <Link to=\"/\" className={styles.logo}>acme</Link>",
            "      <nav className={styles.nav}>",
            "        <Link to=\"/new\">New</Link>",
            "        <Link to=\"/sale\">Sale</Link>",
            "      </nav>",
            "      <CartButton />",
            "    </header>",
            "  )",
            "}",
        )

    val FINDINGS =
        """
        Here's what I found:

        | Where | What | Count |
        | --- | --- | ---: |
        | `src/theme/tokens.ts` | Colour tokens, light only | 6 |
        | `src/theme/global.css` | Tokens as CSS variables | 6 |
        | `tailwind.config.ts` | Maps the variables to classes | 5 |
        | Components and pages | Hard-coded hex values | 9 |

        The good news: most components already use token classes like `bg-surface` and `text-strong`, so once the variables switch, they follow. The nine hard-coded values need fixing by hand; I'll do those last, after the theme itself works.
        """.trimIndent()

    val TOKENS_PATCH =
        """
        --- a/src/theme/tokens.ts
        +++ b/src/theme/tokens.ts
        @@ -1,8 +1,31 @@
        -export const colors = {
        -  background: "#fafafa",
        -  surface: "#ffffff",
        -  border: "#e4e4e7",
        -  strong: "#18181b",
        -  muted: "#71717a",
        -  accent: "#0d9488",
        -}
        +export type Theme = "light" | "dark"
        +export type ThemePreference = Theme | "system"
        +
        +export const colors: Record<Theme, Record<string, string>> = {
        +  light: {
        +    background: "#fafafa",
        +    surface: "#ffffff",
        +    border: "#e4e4e7",
        +    strong: "#18181b",
        +    muted: "#71717a",
        +    accent: "#0d9488",
        +  },
        +  dark: {
        +    background: "#09090b",
        +    surface: "#18181b",
        +    border: "#27272a",
        +    strong: "#fafafa",
        +    muted: "#a1a1aa",
        +    accent: "#2dd4bf",
        +  },
        +}
        +
        +export function cssVariables(theme: Theme): string {
        +  return Object.entries(colors[theme])
        +    .map(([name, value]) => `--color-${'$'}{name}: ${'$'}{value};`)
        +    .join("\n")
        +}

         export const radius = { small: 6, medium: 12, large: 20 }
        """.trimIndent()

    val PROVIDER_FILE =
        """
        import { createContext, useContext, useEffect, useMemo, useState } from "react"
        import type { Theme, ThemePreference } from "./tokens"

        const storageKey = "acme.theme"
        const query = "(prefers-color-scheme: dark)"

        type ThemeContextValue = {
          theme: Theme
          preference: ThemePreference
          setTheme: (theme: Theme) => void
        }

        const ThemeContext = createContext<ThemeContextValue | null>(null)

        function systemTheme(): Theme {
          return window.matchMedia(query).matches ? "dark" : "light"
        }

        export function ThemeProvider({ children }: { children: React.ReactNode }) {
          const [preference, setPreference] = useState<ThemePreference>(
            () => (localStorage.getItem(storageKey) as ThemePreference | null) ?? "system",
          )
          const [system, setSystem] = useState<Theme>(systemTheme)

          useEffect(() => {
            const media = window.matchMedia(query)
            const onChange = () => setSystem(systemTheme())
            media.addEventListener("change", onChange)
            return () => media.removeEventListener("change", onChange)
          }, [])

          const theme = preference === "system" ? system : preference

          useEffect(() => {
            document.documentElement.dataset.theme = theme
          }, [theme])

          const value = useMemo(
            () => ({ theme, preference, setTheme: (next: Theme) => setPreference(next) }),
            [theme, preference],
          )
          return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
        }

        export function useTheme() {
          const value = useContext(ThemeContext)
          if (!value) throw new Error("useTheme needs a ThemeProvider")
          return value
        }
        """.trimIndent()

    val TOGGLE_FILE =
        """
        import { useTheme } from "../theme/ThemeProvider"
        import { MoonIcon, MonitorIcon, SunIcon } from "./icons"
        import styles from "./ThemeToggle.module.css"

        const next = { light: "dark", dark: "system", system: "light" } as const
        const labels = { light: "Light", dark: "Dark", system: "System" } as const

        export function ThemeToggle() {
          const { preference, setTheme } = useTheme()
          const Icon = preference === "light" ? SunIcon : preference === "dark" ? MoonIcon : MonitorIcon
          return (
            <button
              className={styles.toggle}
              onClick={() => setTheme(next[preference])}
              aria-label={`Theme: ${'$'}{labels[preference]}`}
            >
              <Icon aria-hidden />
            </button>
          )
        }
        """.trimIndent()

    val HEADER_PATCH =
        """
        --- a/src/components/Header.tsx
        +++ b/src/components/Header.tsx
        @@ -1,5 +1,6 @@
         import { Link } from "react-router-dom"
         import { CartButton } from "./CartButton"
        +import { ThemeToggle } from "./ThemeToggle"
         import styles from "./Header.module.css"

         export function Header() {
        @@ -11,6 +12,7 @@ export function Header() {
                 <Link to="/sale">Sale</Link>
               </nav>
        +      <ThemeToggle />
               <CartButton />
             </header>
           )
        """.trimIndent()

    val INDEX_PATCH =
        """
        --- a/index.html
        +++ b/index.html
        @@ -4,6 +4,13 @@
             <meta charset="UTF-8" />
             <meta name="viewport" content="width=device-width, initial-scale=1.0" />
             <title>acme</title>
        +    <script>
        +      // Set the theme before the first paint, so a dark page never flashes white.
        +      const stored = localStorage.getItem("acme.theme")
        +      const dark = window.matchMedia("(prefers-color-scheme: dark)").matches
        +      document.documentElement.dataset.theme =
        +        stored === "light" || stored === "dark" ? stored : dark ? "dark" : "light"
        +    </script>
           </head>
        """.trimIndent()

    val typecheckFailure =
        listOf(
            "> acme-web@1.4.0 typecheck",
            "> tsc --noEmit",
            "",
            "src/components/ThemeToggle.tsx:11:38 - error TS2345: Argument of type '\"system\"' is not assignable to parameter of type 'Theme'.",
            "",
            "11       onClick={() => setTheme(next[preference])}",
            "                                        ~~~~~~~~~~~~~~~~",
            "",
            "Found 1 error in src/components/ThemeToggle.tsx:11",
        )

    const val TYPES_REASONING =
        "The toggle cycles through light, dark and system, but `setTheme` only takes a `Theme`. The provider should " +
            "store the user's *preference*, which can be system, apart from the theme it resolves to. Renaming the setter " +
            "to `setPreference` makes that obvious at the call site."

    val PROVIDER_PATCH =
        """
        --- a/src/theme/ThemeProvider.tsx
        +++ b/src/theme/ThemeProvider.tsx
        @@ -7,7 +7,7 @@ const query = "(prefers-color-scheme: dark)"
         type ThemeContextValue = {
           theme: Theme
           preference: ThemePreference
        -  setTheme: (theme: Theme) => void
        +  setPreference: (preference: ThemePreference) => void
         }
        @@ -38,7 +38,10 @@ export function ThemeProvider({ children }: { children: React.ReactNode }) {
           const value = useMemo(
        -    () => ({ theme, preference, setTheme: (next: Theme) => setPreference(next) }),
        +    () => ({ theme, preference, setPreference: (next: ThemePreference) => {
        +      if (next === "system") localStorage.removeItem(storageKey)
        +      else localStorage.setItem(storageKey, next)
        +      setPreference(next)
        +    } }),
             [theme, preference],
           )
        """.trimIndent()

    const val STEER = "Also make sure the checkout's card form stays readable in dark mode."

    val typecheckPass =
        listOf(
            "> acme-web@1.4.0 typecheck",
            "> tsc --noEmit",
            "",
            "✔ No type errors",
        )

    val themeTests =
        listOf(
            "> acme-web@1.4.0 test",
            "> vitest run theme",
            "",
            " RUN  v2.1.4 /Users/example/acme-web",
            "",
            " ✓ src/theme/tokens.test.ts (4 tests) 12ms",
            " ✓ src/theme/ThemeProvider.test.tsx (6 tests) 48ms",
            "   ✓ follows the system setting on first load",
            "   ✓ remembers a manual choice",
            "   ✓ switches back to system and forgets the choice",
            "   ✓ sets data-theme before children render",
            "   ✓ follows a system change while on system",
            "   ✓ ignores an unknown stored value",
            " ✓ src/components/ThemeToggle.test.tsx (5 tests) 61ms",
            " ✓ src/components/Header.test.tsx (3 tests) 22ms",
            "",
            " Test Files  4 passed (4)",
            "      Tests  18 passed (18)",
            "   Duration  1.84s",
        )

    val SUMMARY =
        """
        ## Dark mode is in

        The storefront now follows the system setting, and the header has a toggle that cycles **Light → Dark → System**. A manual choice is kept in local storage; *System* clears it.

        ### How it fits together

        1. `tokens.ts` holds a light and a dark palette and turns either into CSS variables.
        2. `ThemeProvider` resolves the preference, listens for `prefers-color-scheme` changes, and sets `data-theme` on `<html>`.
        3. An inline script in `index.html` sets the attribute before React loads, so a dark page never flashes white.
        4. `ThemeToggle` only calls `setPreference()`; it never touches the DOM.

        ```tsx
        export function ThemeToggle() {
          const { preference, setPreference } = useTheme()
          return (
            <button aria-label={`Theme: ${'$'}{labels[preference]}`} onClick={() => setPreference(next[preference])}>
              <ThemeIcon preference={preference} />
            </button>
          )
        }
        ```

        The screenshots above are the home page; here's the product page on a phone, light and dark:
        """.trimIndent()

    val CHECKS =
        """
        | Check | Result |
        | --- | --- |
        | Typecheck | ✔ no errors |
        | Unit tests | ✔ 18 passed |
        | Contrast (WCAG AA) | ✔ every text token is 4.5:1 or better |

        > Nine places still hard-code colours, so they won't switch yet. That's the last item on the list.
        """.trimIndent()

    // endregion

    // region Turn 2: the steer

    const val CHECKOUT_REASONING =
        "The card form has its own CSS module with a white background and a light grey placeholder, so in dark mode " +
            "it would be a white box on a near-black page. It needs the surface, border and muted tokens. The card brand " +
            "logos are dark on transparent, so they also need a light outline to stay visible."

    val cardFormFile =
        listOf(
            "import styles from \"./CardForm.module.css\"",
            "import { BrandIcon } from \"./BrandIcon\"",
            "",
            "export function CardForm({ onSubmit }: Props) {",
            "  return (",
            "    <form className={styles.form} onSubmit={onSubmit}>",
            "      <label className={styles.label}>Card number</label>",
            "      <div className={styles.field}>",
            "        <input className={styles.input} inputMode=\"numeric\" placeholder=\"1234 1234 1234 1234\" />",
            "        <BrandIcon className={styles.brand} />",
            "      </div>",
            "    </form>",
            "  )",
            "}",
        )

    val cardFormMatches =
        listOf(
            "src/checkout/CardForm.module.css:4:  background: #fff;",
            "src/checkout/CardForm.module.css:9:  color: #a1a1aa;",
            "src/checkout/CardForm.module.css:15:  border: 1px solid #e4e4e7;",
        )

    const val QUEUED_PROMPT = "Then audit the other pages for hard-coded colours, in parallel."

    val CARD_FORM_CSS_PATCH =
        """
        --- a/src/checkout/CardForm.module.css
        +++ b/src/checkout/CardForm.module.css
        @@ -1,17 +1,21 @@
         .form {
           display: grid;
           gap: 12px;
        -  background: #fff;
        +  background: var(--color-surface);
         }

         .input::placeholder {
        -  color: #a1a1aa;
        +  color: var(--color-muted);
         }

         .field {
           display: flex;
           align-items: center;
        -  border: 1px solid #e4e4e7;
        +  border: 1px solid var(--color-border);
           border-radius: 12px;
         }
        +
        +[data-theme="dark"] .brand {
        +  filter: drop-shadow(0 0 1px rgb(255 255 255 / 0.6));
        +}
        """.trimIndent()

    val CARD_FORM_PATCH =
        """
        --- a/src/checkout/CardForm.tsx
        +++ b/src/checkout/CardForm.tsx
        @@ -8,7 +8,11 @@ export function CardForm({ onSubmit }: Props) {
               <div className={styles.field}>
        -        <input className={styles.input} inputMode="numeric" placeholder="1234 1234 1234 1234" />
        +        <input
        +          className={styles.input}
        +          inputMode="numeric"
        +          autoComplete="cc-number"
        +          placeholder="1234 1234 1234 1234"
        +        />
                 <BrandIcon className={styles.brand} />
        """.trimIndent()

    val checkoutTests =
        listOf(
            "> acme-web@1.4.0 test",
            "> vitest run checkout",
            "",
            " ✓ src/checkout/CardForm.test.tsx (5 tests) 41ms",
            " ✓ src/checkout/Summary.test.tsx (4 tests) 27ms",
            " ✓ src/checkout/coupon.test.ts (2 tests) 6ms",
            "",
            " Test Files  3 passed (3)",
            "      Tests  11 passed (11)",
        )

    const val CHECKOUT_REPLY =
        "The card form now uses the surface and border tokens, the placeholder uses `muted`, and the card brand " +
            "logos get a soft light outline in dark mode so the marks don't disappear. I also added " +
            "`autoComplete=\"cc-number\"` while I was there, so phones offer saved cards. All 11 checkout tests pass."

    // endregion

    // region Turn 3: the queued audit

    const val AUDIT_INTRO =
        "I'll split the audit in two: **explore** takes the product and search pages, **general** takes account " +
            "and checkout. Each one lists the hard-coded colours it finds and the token that should replace them."

    const val PAGES_AUDIT_RESULT =
        "Product and search: 4 hard-coded colours. Product.tsx border → `border`; Search.tsx highlight → a new " +
            "`highlight` token; ProductCard.module.css background → `surface`, caption → `muted`."

    const val ACCOUNT_AUDIT_RESULT =
        "Account and checkout: 3 hard-coded colours. Account.tsx panel → `surface`; Summary.tsx divider → `border`; " +
            "Footer.tsx caption → `muted`."

    val AUDIT_FINDINGS =
        """
        Both audits are back. Seven places still hard-code a colour:

        | File | Value | Replace with |
        | --- | --- | --- |
        | `components/ProductCard.module.css` | `#ffffff` | `var(--color-surface)` |
        | `components/ProductCard.module.css` | `#52525b` | `var(--color-muted)` |
        | `components/Footer.tsx` | `#71717a` | `text-muted` |
        | `pages/Product.tsx` | `#e4e4e7` | `border-border` |
        | `pages/Search.tsx` | `#fef08a` | a new `highlight` token |
        | `pages/Account.tsx` | `#f4f4f5` | `bg-surface` |
        | `checkout/Summary.tsx` | `#e4e4e7` | `border-border` |

        Search's highlight is the only one without a token yet. Yellow on near-black is too loud, so the dark value is a muted amber instead.
        """.trimIndent()

    /** The audit's fixes: a path and its patch. */
    val auditFixes: List<Pair<String, String>> =
        listOf(
            "src/components/ProductCard.module.css" to
                """
                --- a/src/components/ProductCard.module.css
                +++ b/src/components/ProductCard.module.css
                @@ -10,7 +10,7 @@
                 .card {
                   border-radius: 16px;
                -  background: #ffffff;
                +  background: var(--color-surface);
                 }
                @@ -25,5 +25,5 @@
                 .caption {
                -  color: #52525b;
                +  color: var(--color-muted);
                 }
                """.trimIndent(),
            "src/components/Footer.tsx" to
                """
                --- a/src/components/Footer.tsx
                +++ b/src/components/Footer.tsx
                @@ -16,5 +16,5 @@ export function Footer() {
                     <footer className="mt-16 py-8">
                -      <p style={{ color: "#71717a" }}>
                +      <p className="text-muted">
                         © acme. All prices include tax.
                """.trimIndent(),
            "src/pages/Product.tsx" to
                """
                --- a/src/pages/Product.tsx
                +++ b/src/pages/Product.tsx
                @@ -42,5 +42,4 @@ export function Product() {
                       <section
                -        style={{
                -          borderColor: "#e4e4e7",
                -        }}
                +        className="border-border"
                       >
                """.trimIndent(),
            "src/pages/Search.tsx" to
                """
                --- a/src/pages/Search.tsx
                +++ b/src/pages/Search.tsx
                @@ -29,5 +29,5 @@ export function Search() {
                   const results = useSearch(query)
                -  const highlight = "#fef08a"
                +  const highlight = "var(--color-highlight)"
                   return <ResultList results={results} highlight={highlight} />
                """.trimIndent(),
            "src/theme/tokens.ts" to
                """
                --- a/src/theme/tokens.ts
                +++ b/src/theme/tokens.ts
                @@ -11,6 +11,7 @@ export const colors: Record<Theme, Record<string, string>> = {
                     muted: "#71717a",
                     accent: "#0d9488",
                +    highlight: "#fef08a",
                   },
                @@ -19,6 +20,7 @@ export const colors: Record<Theme, Record<string, string>> = {
                     muted: "#a1a1aa",
                     accent: "#2dd4bf",
                +    highlight: "#78350f",
                   },
                """.trimIndent(),
            "src/pages/Account.tsx" to
                """
                --- a/src/pages/Account.tsx
                +++ b/src/pages/Account.tsx
                @@ -56,5 +56,3 @@ export function Account() {
                       <div
                -        style={{
                -          background: "#f4f4f5",
                -        }}
                +        className="bg-surface"
                       >
                """.trimIndent(),
            "src/checkout/Summary.tsx" to
                """
                --- a/src/checkout/Summary.tsx
                +++ b/src/checkout/Summary.tsx
                @@ -20,5 +20,5 @@ export function Summary({ cart }: Props) {
                       <Row label="Subtotal" value={cart.subtotal} />
                -      <hr style={{ borderColor: "#e4e4e7" }} />
                +      <hr className="border-border" />
                       <Row label="Total" value={cart.total} strong />
                """.trimIndent(),
        )

    val lintPass =
        listOf(
            "> npx stylelint \"src/**/*.css\"",
            "",
            "✔ 23 files checked, no problems",
        )

    const val CHART_INTRO =
        "The CSS got smaller too, because each colour is one variable now instead of a rule per component. Here's " +
            "the CSS each page loads, before and after:"

    const val AUDIT_WRAP_UP =
        "Every page now switches with the theme, the checkout included, and the lint rule `color-no-hex` is on so new " +
            "hard-coded colours fail the build. That's all six todos done."

    // endregion

    // region Turn 4: release notes

    const val RELEASE_PROMPT = "Write the release notes and a short migration guide for the other teams."

    const val RELEASE_REASONING =
        "Two audiences: customers want to know dark mode exists and how to switch it; the other teams need to know " +
            "the token names changed shape and that hex values now fail lint. I'll check the changelog format and the " +
            "theming docs first so the notes match what's there."

    val changelogFile =
        listOf(
            "# Changelog",
            "",
            "## 1.4.0",
            "",
            "- Coupon codes at checkout",
            "- Faster product images",
            "",
            "## 1.3.2",
            "",
            "- Fix the cart badge count after removing an item",
        )

    val docsFiles =
        listOf(
            "docs/theming.md",
            "docs/components.md",
            "docs/release-process.md",
        )

    const val FETCHED_DOCS =
        "# Theming\n\nTokens live in `src/theme/tokens.ts`. Components read them through Tailwind classes or " +
            "`var(--color-*)`. Never hard-code a colour; add a token instead."

    val RELEASE_NOTES =
        """
        # acme-web 1.5.0

        ## Dark mode

        The storefront now has a **dark theme**. It follows the system setting by default, and the new toggle in the header switches between *Light*, *Dark* and *System*. The choice is remembered on this device.

        - Every page switches, checkout included
        - No white flash on load: the theme is set before the page paints
        - Text meets WCAG AA contrast in both themes

        ## For developers

        Colour tokens now have a value per theme. Read them the same way as before:

        ```css
        .card {
          background: var(--color-surface);
          border: 1px solid var(--color-border);
        }
        ```

        To read the theme in a component, use the hook:

        ```ts
        const { theme, preference, setPreference } = useTheme()
        if (theme === "dark") chart.setPalette(darkPalette)
        ```

        The native apps read the same tokens from the design export:

        ```swift
        let surface = Color("surface")
        let border = Color("border")
        ```

        ```kotlin
        val surface = colorResource(R.color.surface)
        val border = colorResource(R.color.border)
        ```

        | Token | Light | Dark |
        | --- | --- | --- |
        | `background` | `#fafafa` | `#09090b` |
        | `surface` | `#ffffff` | `#18181b` |
        | `border` | `#e4e4e7` | `#27272a` |
        | `strong` | `#18181b` | `#fafafa` |
        | `muted` | `#71717a` | `#a1a1aa` |
        | `accent` | `#0d9488` | `#2dd4bf` |
        | `highlight` | `#fef08a` | `#78350f` |

        > Screenshots from the release build, light and dark:
        """.trimIndent()

    val MIGRATION_GUIDE =
        """
        ## Migration guide

        Most code needs no change. Check these three things:

        1. **Hard-coded colours fail lint now.** Replace a hex value with the token that means the same thing. If there isn't one, add it to `tokens.ts` with a light *and* a dark value.
        2. **`colors` is keyed by theme.** Code that imported `colors.surface` directly should read `colors.light.surface`, or better, use the CSS variable.
        3. **Images with white backgrounds** look like stickers on a dark page. Use transparent PNGs, or wrap them in a `surface` card.

        ### Checklist for a page

        - [ ] No hex values left (`npx stylelint` is clean)
        - [ ] Looks right with `data-theme="dark"` on `<html>`
        - [ ] Charts and maps use the theme's palette
        - [ ] Screenshots in the docs show both themes

        Questions go to the design-system channel. The theming docs at [example.com/docs/theming](https://example.com/docs/theming) have the full token list.
        """.trimIndent()

    // endregion

    // region Turn 5: visual regression tests

    const val SNAPSHOT_PROMPT =
        "Add a visual regression test that screenshots the main pages in both themes, so dark mode can't quietly break."

    const val SNAPSHOT_REASONING =
        "Playwright already runs against the preview build in CI. One test per page and theme, with the theme forced " +
            "through local storage before the page loads, gives stable screenshots. Web fonts and the product photos have " +
            "to be stubbed, or the snapshots will drift on every run. Four pages in two themes is eight snapshots, which " +
            "is still quick enough to run on every pull request."

    val specFiles =
        listOf(
            "tests/checkout.spec.ts",
            "tests/search.spec.ts",
            "tests/fixtures/products.json",
        )

    val playwrightConfigFile =
        listOf(
            "import { defineConfig, devices } from \"@playwright/test\"",
            "",
            "export default defineConfig({",
            "  testDir: \"./tests\",",
            "  webServer: { command: \"npm run preview\", port: 4173 },",
            "  use: { baseURL: \"https://preview.example.com\" },",
            "  projects: [",
            "    { name: \"chromium\", use: { ...devices[\"Desktop Chrome\"] } },",
            "  ],",
            "})",
        )

    val THEMES_SPEC_FILE =
        """
        import { expect, test } from "@playwright/test"

        const pages = ["/", "/product/aurora-lamp", "/search?q=lamp", "/checkout"]
        const themes = ["light", "dark"] as const

        test.beforeEach(async ({ page }) => {
          // Stable pixels: no web fonts, no remote product photos.
          await page.route("**/*.woff2", (route) => route.abort())
          await page.route("**/images/**", (route) => route.fulfill({ path: "tests/fixtures/placeholder.png" }))
        })

        for (const theme of themes) {
          for (const path of pages) {
            test(`${'$'}{path} · ${'$'}{theme}`, async ({ page }) => {
              await page.addInitScript((value) => localStorage.setItem("acme.theme", value), theme)
              await page.goto(path)
              await expect(page.locator("html")).toHaveAttribute("data-theme", theme)
              await expect(page).toHaveScreenshot({ fullPage: true, maxDiffPixelRatio: 0.01 })
            })
          }
        }
        """.trimIndent()

    val PLAYWRIGHT_CONFIG_PATCH =
        """
        --- a/playwright.config.ts
        +++ b/playwright.config.ts
        @@ -5,6 +5,10 @@ export default defineConfig({
           use: { baseURL: "https://preview.example.com" },
           projects: [
             { name: "chromium", use: { ...devices["Desktop Chrome"] } },
        +    { name: "phone", use: { ...devices["Pixel 7"] } },
           ],
        +  expect: {
        +    toHaveScreenshot: { animations: "disabled", caret: "hide" },
        +  },
         })
        """.trimIndent()

    val playwrightRun =
        listOf(
            "> npx playwright test themes",
            "",
            "Running 16 tests using 4 workers",
            "",
            "  ✓   1 [chromium] › themes.spec.ts:15:9 › / · light (1.4s)",
            "  ✓   2 [chromium] › themes.spec.ts:15:9 › /product/aurora-lamp · light (1.6s)",
            "  ✓   3 [chromium] › themes.spec.ts:15:9 › /search?q=lamp · light (1.3s)",
            "  ✓   4 [chromium] › themes.spec.ts:15:9 › /checkout · light (1.8s)",
            "  ✓   5 [chromium] › themes.spec.ts:15:9 › / · dark (1.2s)",
            "  ✓   6 [chromium] › themes.spec.ts:15:9 › /product/aurora-lamp · dark (1.5s)",
            "  ✓   7 [chromium] › themes.spec.ts:15:9 › /search?q=lamp · dark (1.3s)",
            "  ✓   8 [chromium] › themes.spec.ts:15:9 › /checkout · dark (1.9s)",
            "  ✓   9 [phone] › themes.spec.ts:15:9 › / · light (1.1s)",
            "  ✓  10 [phone] › themes.spec.ts:15:9 › /product/aurora-lamp · light (1.4s)",
            "  ✓  11 [phone] › themes.spec.ts:15:9 › /search?q=lamp · light (1.2s)",
            "  ✓  12 [phone] › themes.spec.ts:15:9 › /checkout · light (1.6s)",
            "  ✓  13 [phone] › themes.spec.ts:15:9 › / · dark (1.1s)",
            "  ✓  14 [phone] › themes.spec.ts:15:9 › /product/aurora-lamp · dark (1.3s)",
            "  ✓  15 [phone] › themes.spec.ts:15:9 › /search?q=lamp · dark (1.2s)",
            "  ✓  16 [phone] › themes.spec.ts:15:9 › /checkout · dark (1.7s)",
            "",
            "  16 passed (11.8s)",
            "",
            "To open last HTML report run:",
            "",
            "  npx playwright show-report",
        )

    val SNAPSHOT_SUMMARY =
        """
        ## Visual regression tests

        `tests/themes.spec.ts` now screenshots four pages in both themes, on a desktop browser and a phone: **16 snapshots**, about 12 seconds on four workers.

        | Page | Light | Dark |
        | --- | :---: | :---: |
        | Home | ✔ | ✔ |
        | Product | ✔ | ✔ |
        | Search | ✔ | ✔ |
        | Checkout | ✔ | ✔ |

        Each test forces the theme through local storage before the page loads, then checks that `data-theme` is set before it takes the screenshot, so a test can't pass by accident on the wrong theme. Fonts and product photos are stubbed, which keeps the pixels stable between runs and machines.

        When a change to the design is intended, update the snapshots and commit them with the change:

        ```bash
        npx playwright test themes --update-snapshots
        git add tests/themes.spec.ts-snapshots
        ```

        > A snapshot that differs by more than 1% of its pixels fails the run, and the HTML report shows the expected, actual and diff images side by side.

        The phone and desktop snapshots are above. That's the dark mode done: tokens, provider, toggle, cleanup, release notes, and a test that keeps it working.
        """.trimIndent()

    // endregion

    // region Changes

    val changedFiles =
        listOf(
            VcsFileStatus("src/theme/tokens.ts", FileDiffStatus.Modified, additions = 26, deletions = 8),
            VcsFileStatus("src/theme/ThemeProvider.tsx", FileDiffStatus.Added, additions = 52, deletions = 0),
            VcsFileStatus("src/components/ThemeToggle.tsx", FileDiffStatus.Added, additions = 21, deletions = 0),
            VcsFileStatus("src/components/Header.tsx", FileDiffStatus.Modified, additions = 2, deletions = 0),
            VcsFileStatus("src/checkout/CardForm.module.css", FileDiffStatus.Modified, additions = 7, deletions = 3),
            VcsFileStatus("src/checkout/CardForm.tsx", FileDiffStatus.Modified, additions = 6, deletions = 1),
            VcsFileStatus("src/pages/Search.tsx", FileDiffStatus.Modified, additions = 1, deletions = 1),
        )

    val turnDiff: List<FileDiff> =
        changedFiles.map { file ->
            val patch =
                when (file.path) {
                    "src/theme/tokens.ts" -> TOKENS_PATCH
                    "src/components/Header.tsx" -> HEADER_PATCH
                    "src/checkout/CardForm.module.css" -> CARD_FORM_CSS_PATCH
                    "src/checkout/CardForm.tsx" -> CARD_FORM_PATCH
                    "src/theme/ThemeProvider.tsx" -> addedPatch(file.path, PROVIDER_FILE)
                    "src/components/ThemeToggle.tsx" -> addedPatch(file.path, TOGGLE_FILE)
                    else -> auditFixes.firstOrNull { it.first == file.path }?.second.orEmpty()
                }
            FileDiff(path = file.path, patch = patch, additions = file.additions, deletions = file.deletions, status = file.status)
        }

    /** A new file as a patch that adds every line. */
    private fun addedPatch(
        path: String,
        content: String,
    ): String {
        val lines = content.split("\n")
        return "--- /dev/null\n+++ b/$path\n@@ -0,0 +1,${lines.size} @@\n" + lines.joinToString("\n") { "+$it" }
    }

    // endregion
}
