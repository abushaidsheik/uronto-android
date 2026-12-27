// Top-level build file. Versions are pinned here so the whole project
// builds the same way locally and on GitHub Actions.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
}

// TEMP DIAGNOSTIC (remove after CI build is green): annotate each task as
// it starts so the failing stage is visible without log access.
gradle.addListener(object : org.gradle.api.execution.TaskExecutionListener {
    override fun beforeExecute(task: Task) {}
    override fun afterExecute(task: Task, state: org.gradle.api.tasks.TaskState) {
        var cause: Throwable? = state.failure
        var depth = 0
        while (cause != null && depth < 5) {
            val msg = (cause.message ?: cause.javaClass.name)
                .replace("\n", " | ").take(900)
            println("::error::DIAG-FAIL[$depth] " + task.path + " " +
                cause.javaClass.name + ": " + msg)
            cause = cause.cause
            depth++
        }
    }
})
allprojects {
    tasks.configureEach {
        val interesting = listOf(
            "process", "compile", "dex", "packageDebug", "assemble"
        ).any { name.contains(it) }
        if (interesting) {
            doFirst { println("::error::DIAG-TASK " + path) }
            doLast { println("::error::DIAG-DONE " + path) }
        }
    }
}
