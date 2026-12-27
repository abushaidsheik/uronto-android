// Top-level build file. Versions are pinned here so the whole project
// builds the same way locally and on GitHub Actions.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
}

// TEMP DIAGNOSTIC (remove after CI build is green): annotate each task as
// it starts so the failing stage is visible without log access.
allprojects {
    tasks.configureEach {
        val interesting = listOf(
            "Manifest", "Resource", "Kotlin", "JavaWithJavac",
            "merge", "package", "process", "compile", "dex", "assemble"
        ).any { name.contains(it) }
        if (interesting) {
            doFirst { println("::error::DIAG-TASK " + path) }
            doLast { println("::error::DIAG-DONE " + path) }
        }
    }
}
