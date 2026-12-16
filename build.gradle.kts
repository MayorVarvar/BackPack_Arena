plugins { base }

for (taskName in listOf("build", "check", "clean")) {
    tasks.named(taskName) {
        dependsOn(gradle.includedBuilds.map { it.task(":$taskName") })
    }
}
