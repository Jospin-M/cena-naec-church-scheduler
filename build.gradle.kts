plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kmp) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
}

allprojects {
    dependencyLocking {
        lockAllConfigurations()
    }
}

tasks.register("checkCommonBoundaries") {
    group = "verification"
    description = "Rejects platform-only imports in shared common source sets."
    val sources = fileTree("shared/src/commonMain") { include("**/*.kt") } +
        fileTree("composeApp/src/commonMain") { include("**/*.kt") }
    inputs.files(sources)
    doLast {
        val platformImport = Regex("""(?m)^\s*import\s+(android\.|java\.|javax\.|platform\.)""")
        val violations = sources.files.filter { platformImport.containsMatchIn(it.readText()) }
        check(violations.isEmpty()) {
            "Platform-only imports in commonMain: ${violations.joinToString { it.relativeTo(rootDir).path }}"
        }
    }
}
