# Lint Rules

This is a small ktlint rule set that enforces the conventions of this codebase. The Spotless convention plugin in `plugins/` loads it
when `app.enableLintRules=true`. There are eleven rules, and they cover:
- Navigation layering
- Compose preview styling
- Metro Dependency injection cleanup
- Declarations that the iOS framework exports to Swift
- Codegen annotation discipline (presenter)
- Color values in app code

## Rules

Every rule reports under the `tvmaniac` rule set ID, so rule IDs in lint output look like `tvmaniac:no-mutating-router-import`.

### `tvmaniac:no-mutating-router-import`

This rule blocks Decompose router mutation imports outside the navigation layer (configurable, see [Navigation layer](#navigation-layer)). The two read only types that presenters and UIs render from (`ChildStack`, `ChildSlot`) stay allowed.

Decompose's `router.stack` and `router.slot` packages hold both read only types and mutation primitives (`StackNavigation`, `SlotNavigation`, `pushNew`, `pop`, `activate`, etc.). We keep mutation inside the navigation layer, where the canonical `Navigator` and `SheetNavigator` live. If any module could import the mutation primitives, any presenter could change the back stack directly and skip the navigation contract.

```kotlin
// Forbidden in features/show-details/presenter:
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.pushNew

// Allowed anywhere:
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.slot.ChildSlot
```

Wildcard imports (for example `com.arkivanov.decompose.router.stack.*`) also fire. A wildcard pulls in the mutation symbols along with the read only ones.

### `tvmaniac:no-navigation-construct-outside-nav`

This rule blocks constructing `StackNavigation()` and `SlotNavigation()` outside the navigation layer (configurable, see [Navigation layer](#navigation-layer)). Type references (parameter types, return types) are fine. Only the construction call fires.

```kotlin
// Forbidden in features/home/presenter:
private val stack = StackNavigation<HomeRoute>()

// Allowed (type reference, not construction):
fun navigate(stack: StackNavigation<HomeRoute>)
```

### `tvmaniac:no-custom-navigator-interface`

This rule blocks feature specific `*Navigator` interfaces. The codebase has two canonical navigators in `navigation/api`: `Navigator` for stack navigation and `SheetNavigator` for modal overlays. Adding a third one needs an architecture review.

```kotlin
// Forbidden:
interface ShowDetailsNavigator

// Allowed:
interface Navigator         // canonical
interface SheetNavigator    // canonical
class DefaultNavigator      // implementation; rule only blocks interfaces
```

### `tvmaniac:no-style-wrapper-in-preview`

This rule blocks extra styling wrappers inside `@Preview` composables (configurable, see [Preview wrappers](#preview-wrappers)). Every preview already runs inside `TvManiacPreviewWrapperProvider`, which applies the project theme and background once. Wrapping the preview body again applies the styling twice. It also lets a single preview drift from the shared preview styling when someone updates the wrapper provider.

```kotlin
// Forbidden:
@Preview
@Composable
private fun DiscoverScreenPreview() {
    TvManiacTheme {
        DiscoverScreen()
    }
}

// Allowed:
@Preview
@PreviewWrapper(TvManiacPreviewWrapperProvider::class)
@Composable
private fun DiscoverScreenPreview() {
    DiscoverScreen()
}
```

The rule fires on any function with an annotation whose simple name contains `"Preview"`. That covers `@Preview`, `@PreviewLightDark`, `@ThemePreviews`, and other multi preview annotations.

### `tvmaniac:metro-redundant-inject`

This rule removes `@Inject` from classes that already carry a Metro `@Contributes...` annotation. Metro applies `@Inject` implicitly when a class has `@ContributesBinding`, `@ContributesIntoSet`, `@ContributesIntoMap`, or `@ContributesTo`. Adding `@Inject` on top is a duplicate and just clutters the declaration.

```kotlin
// Forbidden:
@ContributesBinding(AppScope::class)
@Inject
class FooImpl : Foo

// Allowed (Metro applies @Inject implicitly):
@ContributesBinding(AppScope::class)
class FooImpl : Foo
```

The rule can autocorrect. It handles both `@Inject` on the class and `@Inject` on the primary constructor (`@Inject constructor(...)`). Either one is removed when the class has a `@Contributes...` annotation.

### Swift export scope

Kotlin/Native writes every public declaration of a module that the iOS framework exports into the Objective-C and Swift header. It also writes each type those declarations use, such as a repository or an interactor from a `data` or `domain` module, and every type those declare in turn. The next three rules keep the dependencies of a presenter out of that header.

The three rules check only these files:

- The file is under `/presenter/src/`, `/nav/src/` or `/ios-framework/src/`.
- The name of its source set starts with `common`, `ios`, `apple` or `native`, and does not contain `test`. `androidMain` and `jvmMain` never reach Swift.

A declaration is exported when it, and every class that contains it, is neither `private` nor `internal` and has no `@HiddenFromObjC`. Metro injects a class that has `@Inject`, `@AssistedInject`, `@ContributesBinding`, `@ContributesIntoSet` or `@ContributesIntoMap`, or whose primary constructor has `@Inject`.

### `tvmaniac:exported-class-internal-constructor`

This rule keeps constructor parameter types out of the header. Metro generates its factories in the same module, so an `internal` constructor still injects.

```kotlin
// Forbidden in features/search/presenter/src/commonMain:
@Inject
public class SearchShowsPresenter(
    private val searchRepository: SearchRepository,
)

// Allowed:
@Inject
public class SearchShowsPresenter internal constructor(
    private val searchRepository: SearchRepository,
)
```

For an exported class that is not an interface, the rule reports:

- A primary constructor that has parameters and is neither `internal` nor `private`, when Metro injects the class or a constructor parameter is a `private val` or `private var`.
- A constructor property of a class that Metro injects, when the property is not `private`, `internal`, `protected` or `override`.

The rule can autocorrect: it makes the constructor or the property `internal`.

### `tvmaniac:injected-class-internal-unless-presenter`

This rule requires every exported class that Metro injects to be `internal`, unless its name ends in `Presenter`. Swift uses only the presenters of these modules. An `internal` constructor does not hide the public functions of a class, so a mapper still exports each type that its functions take.

```kotlin
// Forbidden in features/statistics/presenter/src/commonMain:
@Inject
public class StatisticsStateMapper(
    private val localizer: Localizer,
)

// Allowed:
@Inject
internal class StatisticsStateMapper(
    private val localizer: Localizer,
)
```

The rule cannot autocorrect, because another module can use the class. Make the class `internal`, or add `@HiddenFromObjC` when another Kotlin module uses it. A Metro graph in another module uses each `@ContributesBinding`, `@ContributesIntoSet` or `@ContributesIntoMap` class that it aggregates, and it does not see an `internal` one.

### `tvmaniac:kotlin-only-declaration-hidden-from-objc`

This rule hides the declarations that only Kotlin uses. Swift gets its state from a presenter and sends it actions, so it needs no top level function or property of these modules, and it creates no binding container. Kotlin/Native exports an extension function on a class as a method of that class, so Swift can call it as `theme.toThemeModel()`. The iOS build fails when Swift calls a hidden declaration: move that mapping into the presenter or into Swift.

```kotlin
// Forbidden in features/rating-sheet/presenter/src/commonMain:
public suspend fun Navigator.promptForEpisodeRating(
    interactor: ShouldPromptForRatingInteractor,
    episodeId: Long,
)

// Allowed:
@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
public suspend fun Navigator.promptForEpisodeRating(
    interactor: ShouldPromptForRatingInteractor,
    episodeId: Long,
)
```

The rule reports an exported declaration of one of these kinds:

- A top level function, except one with a `reified` type parameter, which Kotlin/Native does not export.
- A top level property that is not `const`.
- A class or object that has `@BindingContainer`.

The rule cannot autocorrect, because the fix needs an opt-in and two imports. Make the declaration `internal`, or add `@HiddenFromObjC` with `@OptIn(ExperimentalObjCRefinement::class)` when another Kotlin module uses it.

### Limits of the Swift export rules

ktlint has no type information, so these rules check visibility and names, never the types that a declaration uses. They do not check:

- The `api` modules that the iOS framework exports, such as `core/feature-flags/api`.
- The public functions and properties of a presenter.
- The interfaces that Metro contributes to the application graph with `@ContributesTo`. Metro adds each one as a supertype of the graph, so their members are in the header.

Spotless reports only the first lint error of each file, and it shows a format change before the lint errors of its module. Run `spotlessApply`, fix the report, and run `spotlessCheck` again until it passes.

### `tvmaniac:presenter-needs-codegen-annotation`

This rule requires every Metro injected presenter class to also carry a codegen annotation that wires it into navigation. It fires on any class that matches all three of these: its simple name ends with `Presenter`, it has `@Inject` or `@AssistedInject`, and it has none of the accepted codegen annotations (`@NavDestination`, `@AppRoot`, `@ChildPresenter`).

```kotlin
// Forbidden:
@Inject
class TrendingShowsPresenter(...)

// Allowed:
@Inject
@NavDestination(
    route = TrendingShowsRoute::class,
    parentScope = ActivityScope::class,
    kind = DestinationKind.SCREEN,
)
class TrendingShowsPresenter(...)

// Allowed (root presenter):
@AppRoot(parentScope = ActivityScope::class)
@AssistedInject
class DefaultRootPresenter(...) : RootPresenter

// Allowed (child presenter owned by a parent):
@Inject
@ChildPresenter(scope = UpNextScope::class, parentScope = ActivityScope::class)
class UpNextPresenter(...)
```

Classes with `@ContributesBinding`, `@ContributesIntoSet`, or `@ContributesIntoMap` are exempt, because Metro wires them through the binding and not through codegen. Abstract and interface presenters are exempt for the same reason. Child presenters annotated with `@ChildPresenter` pass the rule directly. Presenters exposed through a hand written `@GraphExtension` opt out by listing their simple class name in `ktlint_tvmaniac_unrouted_presenters`. See [Codegen exemptions](#codegen-exemptions).

Some composables render a presenter without being navigation destinations. Examples are a host that places child component composables directly, or an embedded reusable component. These are plain composables and carry no UI annotation. We deliberately have no rule that requires one. A ktlint rule cannot resolve the presenter's type, so it cannot tell an embedded child UI from a routed screen. Codegen only wires annotated presenters (`@NavDestination`, `@AppRoot`, `@ChildPresenter`) and the `@ScreenUi`/`@SheetUi`/`@TabUi`/`@AppRootUi` composables.

### `tvmaniac:no-manual-nav-binding`

This rule blocks a handwritten `@Provides @IntoSet` function with the declared return type `NavRoot`, `NavRootBinding`, `NavDestination` or `NavRouteBinding`. The codegen already writes the ones that a presenter with `@NavDestination` needs. A second provider conflicts with the generated one, or drifts away from it. The rule does not see the type of a function that declares none.

```kotlin
// Forbidden:
@ContributesTo(ActivityScope::class)
interface ProgressRootBinding {
    companion object {
        @Provides
        @IntoSet
        fun provideProgressRoot(): NavRoot = ProgressRoot
    }
}

// Allowed (the codegen writes the binding):
@Inject
@NavDestination(
    route = ProgressRoot::class,
    parentScope = ActivityScope::class,
    kind = DestinationKind.TAB_ROOT,
)
class ProgressPresenter(...)
```

The rule cannot autocorrect. Delete the provider, and the `@ContributesTo` interface around it when it becomes empty. Add `@NavDestination` to the presenter if it has none.

### `tvmaniac:no-color-literal`

This rule reports color values in app code, so that each color comes from the theme or the token file. It reports a `Color(...)`, `Color.hsl(...)` or `Color.hsv(...)` call of Compose with a number argument, such as a hex number, a decimal, `red = 0` or a calculation like `73 / 255f`. One number is enough, so the rule also reports a call where only `alpha` is a number. It also reports the named colors of Compose: `Black`, `DarkGray`, `Gray`, `LightGray`, `White`, `Red`, `Green`, `Blue`, `Yellow`, `Cyan` and `Magenta`.

```kotlin
// Forbidden:
val background = Color(0xFF0049C7)
val content = Color.White
val selected = Color.Companion.White
val accent = Color.hsl(210f, 1f, 0.4f)
val scrim = Color(red, green, blue, alpha = 0.8f)

// Allowed:
val clear = Color.Transparent
val fallback = Color.Unspecified
val primary = Color(colors.primary)
```

A name counts only when the file imports `androidx.compose.ui.graphics.Color`, with or without an alias, or `androidx.compose.ui.graphics.*`, or when the code spells the full name. An import of a named color, such as `androidx.compose.ui.graphics.Color.Companion.White`, is reported too. The rule does not report `android.graphics.Color`.

The rule checks only main source folders: the files under `src/main/` and `src/<name>Main/`, such as `src/commonMain/`. It does not check test source folders, so a test can compare a color with a fixed value. It also skips a sample project in test resources, such as `src/test/resources/sample/src/main/kotlin/`. The rule reads only the path of a file, so a package or a parent folder that spells `src/main/kotlin` or `src/work/kotlin` can give a wrong result.

The rule cannot autocorrect and has no setting. To switch it off in a project, add this to `.editorconfig`:

```
[*.{kt,kts}]
ktlint_tvmaniac_no-color-literal = disabled
```

## Codegen exemptions

The `tvmaniac:presenter-needs-codegen-annotation` rule reads one `.editorconfig` property. It lists the presenters that opt out of the requirement.

### `ktlint_tvmaniac_unrouted_presenters`

This is a comma separated list of simple class names for presenters that are deliberately not wired through codegen. Use it for presenters exposed through a hand written `@GraphExtension`. A child presenter that the codegen should wire takes `@ChildPresenter` instead.

```
[*.{kt,kts}]
ktlint_tvmaniac_unrouted_presenters = UpNextPresenter, CalendarPresenter
```

- **Default**: empty. Every Metro injected `Presenter` class must carry `@NavDestination`, `@AppRoot`, or `@ChildPresenter`.
- **Matching** ignores case.
- **Whitespace** around entries is trimmed; **blank entries** are ignored.
- Setting the property to `unset` (or leaving the value empty) keeps the default empty list.

## Navigation layer

The `tvmaniac:no-mutating-router-import` and `tvmaniac:no-navigation-construct-outside-nav` rules need to know which modules make up the navigation layer. Both read the same `.editorconfig` property:

```
[*.{kt,kts}]
ktlint_tvmaniac_navigation_module_paths = navigation
```

- **Default**: `navigation`. Any file under a directory named `navigation/` counts as part of the navigation layer.
- **Multiple roots**: comma separated, for example `navigation, routing`. This helps during a rename, or when the navigation layer is split across two top level groups.
- **Multi-segment entries**: keep the slashes, for example `feature/nav`. The entry is matched as `/feature/nav/`.
- **Slash trimming**: leading and trailing slashes are stripped, so `/navigation/` and `navigation` behave the same.
- **Blank entries** are ignored. If you set the property to `unset` (or leave the value empty), no path counts as the navigation layer. Both rules then fire everywhere their main check matches.
- **Case sensitive**: the path match follows the casing on disk.

## Preview wrappers

The `tvmaniac:no-style-wrapper-in-preview` rule reads two `.editorconfig` properties to decide which calls inside a `@Preview` body count as extra styling wrappers. Either one alone is enough to trigger a violation, and you can combine them.

### `ktlint_tvmaniac_preview_wrappers`

This is a comma separated list of simple call names. Each entry is matched as a literal name against the call site.

```
[*.{kt,kts}]
ktlint_tvmaniac_preview_wrappers = TvManiacTheme, TvManiacBackground, Surface, MaterialTheme
```

- **Default**: `TvManiacTheme, TvManiacBackground, Surface, MaterialTheme`. This catches the project's design system wrappers, plus the two generic Material wrappers a developer is most likely to use instead.
- **Whitespace** around entries is trimmed; **blank entries** are ignored.
- Setting the property to `unset` (or leaving the value empty) turns off simple name matching. The rule then relies only on `ktlint_tvmaniac_preview_wrapper_packages`, and fires nowhere if both are empty.

### `ktlint_tvmaniac_preview_wrapper_packages`

This is a comma separated list of fully qualified name prefixes. The rule reads the file's `import` directives to resolve each call's simple name to its FQN. It then checks whether that FQN equals, or starts with, any configured prefix.

```
[*.{kt,kts}]
ktlint_tvmaniac_preview_wrapper_packages = com.thomaskioko.tvmaniac.designsystem.theme, androidx.compose.material3.Surface
```

- **Default**: empty.
- Use this one to survive renames. Say someone renames `TvManiacTheme` to `MyAppTheme` inside `com.thomaskioko.tvmaniac.designsystem.theme`. If that package is in the prefix set, the rule still catches it, even though the new name is not in `ktlint_tvmaniac_preview_wrappers`.
- Each entry can be a **package name** (such as `com.example.theme`) or a **complete symbol FQN** (such as `androidx.compose.material3.Surface`). A match is either exact equality or `prefix.` followed by more characters.
- **Star imports** (for example `import com.example.theme.*`) cannot be resolved without type information. A call that comes from a star import will not match a package prefix. In that case, list the symbol name in `ktlint_tvmaniac_preview_wrappers`.

## Loading

ktlint finds rule sets through the Java service loader. The published `lint-rules` jar has a service file at `META-INF/services/com.pinterest.ktlint.cli.ruleset.core.api.RuleSetProviderV3` that points at `TvManiacRuleSetProvider`. Spotless picks up the jar when it is on the formatter task's classpath. With `app.enableLintRules=true` in `gradle.properties`, the Spotless convention plugin in `plugins/` puts it there for every module that applies a `scaffold {}` plugin.

To turn on the rule set in a project that does not use the convention plugins:

```kotlin
// build.gradle.kts
spotless {
    kotlin {
        ktlint("1.5.0").customRuleSets(
            listOf("io.github.thomaskioko.gradle.plugins:lint-rules:<version>"),
        )
    }
}
```

## Adding rules

Adding a rule takes four steps:

1. Add a Kotlin file under `lint-rules/src/main/kotlin/io/github/thomaskioko/gradle/plugins/lint/`. The class extends `Rule` (and usually `RuleAutocorrectApproveHandler`). It carries a `RuleId("tvmaniac:<rule-id>")` and the shared `RULE_ABOUT` metadata.
2. Add a matching test under `lint-rules/src/test/kotlin/...` using `KtLintAssertThat.assertThatRule { YourRule() }`. Cover both the cases where the rule fires and the cases where it does not.
3. Register the rule in `TvManiacRuleSetProvider.getRuleProviders()`.
4. Run `./gradlew :lint-rules:test` to check the new tests pass, and `./gradlew :lint-rules:spotlessCheck` to check formatting.

## References

- ktlint: https://pinterest.github.io/ktlint/
- ktlint custom rule sets: https://pinterest.github.io/ktlint/latest/api/custom-rule-set/
- Decompose: https://arkivanov.github.io/Decompose/
- Spotless: https://github.com/diffplug/spotless/tree/main/plugin-gradle
