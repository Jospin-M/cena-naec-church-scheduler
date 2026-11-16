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
    description = "Checks SDK imports, system access, and shared-core dependency boundaries."
    val sources = fileTree("shared/src/commonMain") { include("**/*.kt") } +
        fileTree("composeApp/src/commonMain") { include("**/*.kt") } +
        fileTree("shared/src/commonTest") { include("**/*.kt") } +
        fileTree("composeApp/src/commonTest") { include("**/*.kt") }
    inputs.files(sources)
    doLast {
        val platformImport = Regex("""(?m)^\s*import\s+(android\.|java\.|javax\.|platform\.|com\.google\.android\.|androidx\.activity\.)""")
        val systemAccess = Regex("""\bClock\s*\.\s*System\b|\bTimeZone\s*\.\s*currentSystemDefault\b|\bSystem\s*\.\s*currentTimeMillis\b""")
        val coreBackReference = Regex("""(?m)^\s*import\s+org\.cenanaec\.(ui\.|shared\.(state|di)\.)""")
        val comments = Regex("""(?s)/\*.*?\*/|(?m)//[^\n]*""")
        val systemAdapter = "shared/src/commonMain/kotlin/org/cenanaec/shared/platform/system/SystemClientEnvironment.kt"
        val violations = mutableListOf<String>()
        sources.files.forEach { file ->
            val path = file.relativeTo(rootDir).invariantSeparatorsPath
            val code = file.readText().replace(comments, "")
            if (platformImport.containsMatchIn(code)) violations += "$path: platform-only SDK import"
            if (path != systemAdapter && systemAccess.containsMatchIn(code)) {
                violations += "$path: direct device clock/zone access outside the system adapter"
            }
            val sharedCore = path.startsWith("shared/src/commonMain/") &&
                listOf("/model/", "/repository/", "/platform/").any { it in path }
            if (sharedCore && coreBackReference.containsMatchIn(code)) {
                violations += "$path: shared core must not depend on UI, state holders, or DI"
            }
        }
        check(violations.isEmpty()) {
            "Common-source boundary violations:\n${violations.joinToString("\n")}"
        }
    }
}
