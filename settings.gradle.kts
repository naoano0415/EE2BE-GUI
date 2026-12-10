rootProject.name = "ee2be-gui"

// Automatically use local ../cli project when present so any CLI update is picked up immediately.
// When EE2BE-GUI is built standalone without ../cli, Gradle resolves com.github.naoano0415:EE2BE from JitPack.
if (file("../cli").exists()) {
    includeBuild("../cli") {
        dependencySubstitution {
            substitute(module("com.github.naoano0415:EE2BE")).using(project(":"))
        }
    }
}
