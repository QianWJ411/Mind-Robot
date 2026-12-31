
import com.gtnewhorizons.retrofuturagradle.minecraft.RunMinecraftTask
import java.util.UUID

plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

// Keep local test identities stable across machines and restarts. Never override in-game ownership.
tasks.named<RunMinecraftTask>("runClient") {
    val differentId = providers.gradleProperty("differentId").isPresent
    userUUID.set(username.map { name ->
        when {
            name == "SquadPilot" -> "cc0b7205-2e48-34af-971c-a9a43b4a1701"
            name == "MindRobotTester" && differentId -> "b201e706-9611-3be4-9b19-fb1d2e05d559"
            name == "MindRobotTester" || name == "SquadHost" -> "31c4910d-9b69-4725-8969-9ed53ac8a7dc"
            else -> UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray()).toString()
        }
    })
}

// This is a Forge mod, not a JUnit test. Compile it during checks and only load it on request.
val gameTest = sourceSets.create("gameTest") {
    compileClasspath += sourceSets.test.get().compileClasspath
}
tasks.named("check") { dependsOn(gameTest.classesTaskName) }

if (providers.gradleProperty("shellTest").isPresent) {
    val mode = if (providers.gradleProperty("differentId").isPresent) "other" else "owner"
    val legacy = providers.gradleProperty("legacyWorld").orNull?.let { file(it) }
    val scenario = if (legacy == null) mode else "legacy-$mode"
    val testDir = layout.buildDirectory.dir("shell-test/$scenario").get().asFile
    val testMod = tasks.register<Jar>("shellTestMod") {
        from(gameTest.output)
        archiveFileName.set("shell-test.jar")
        destinationDirectory.set(layout.buildDirectory.dir("shell-test"))
    }
    tasks.named<RunMinecraftTask>("runClient") {
        username.set("MindRobotTester")
        classpath(testMod)
        workingDir(testDir)
        systemProperty("mindrobot.mode", mode)
        if (legacy != null) systemProperty("mindrobot.legacy", legacy.absolutePath)
        val result = testDir.resolve("result.txt")
        doFirst {
            testDir.resolve("config").mkdirs()
            result.writeText("Test did not complete")
        }
        doLast {
            check(result.readText().startsWith("PASS")) { result.readText() }
        }
    }
}
