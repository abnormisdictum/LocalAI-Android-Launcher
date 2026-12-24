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
        // The speech engine and its small model, from the engine's own releases. Their checksums are in gradle/verification-metadata.xml.
        ivy("https://github.com/k2-fsa/sherpa-onnx/releases/download") {
            patternLayout { artifact("v[revision]/[module]-[revision].[ext]"); artifact("[revision]/[module].[ext]") }
            metadataSources { artifact() }
            content { includeGroup("k2-fsa") }
        }
        // The AI engine's source, at one fixed version. It is built with the app.
        ivy("https://codeload.github.com") {
            patternLayout { artifact("[organisation]/[module]/tar.gz/refs/tags/[revision]") }
            metadataSources { artifact() }
            content { includeGroup("ggml-org") }
        }
    }
}
rootProject.name = "LocalAILauncher"

include(":contracts", ":app")
// Every folder in modules/ is one feature. A module may use :contracts and nothing else of ours.
rootDir.resolve("modules").listFiles { file -> file.isDirectory }!!.sorted().forEach { include(":modules:${it.name}") }
