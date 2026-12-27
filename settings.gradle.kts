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
println(
    "::warning::DIAG ANDROID_HOME=" + System.getenv("ANDROID_HOME") +
        " ANDROID_SDK_ROOT=" + System.getenv("ANDROID_SDK_ROOT") +
        " JAVA_HOME=" + System.getenv("JAVA_HOME") +
        " java=" + System.getProperty("java.version") +
        " gradle=" + gradle.gradleVersion
)
