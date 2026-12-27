pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "UrontoVPN"
include(":app")

// TEMP DIAGNOSTIC (remove after CI build is green): surface runner env as
// a GitHub annotation so the failure stage is visible without log access.
gradle.buildFinished { buildResult ->
    val failure = buildResult.failure
    if (failure != null) {
        var cause: Throwable? = failure
        var depth = 0
        while (cause != null && depth < 6) {
            val msg = (cause.message ?: cause.javaClass.name)
                .replace("\n", " | ").take(900)
            println("::error::DIAG-FAIL[$depth] ${cause.javaClass.name}: $msg")
            cause = cause.cause
            depth++
        }
    }
}
