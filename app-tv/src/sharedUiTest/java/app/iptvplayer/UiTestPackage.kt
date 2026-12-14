package app.iptvplayer

internal const val UI_TEST_PACKAGE = "io.github.divarion_d.fervotv.uitest"
internal const val F79_UI_TEST_PACKAGE = "$UI_TEST_PACKAGE.f79"

internal fun requireUiTestPackage(packageName: String) {
    require(packageName == UI_TEST_PACKAGE || packageName == F79_UI_TEST_PACKAGE) { "Refusing to modify non-UI-test package: $packageName" }
}
