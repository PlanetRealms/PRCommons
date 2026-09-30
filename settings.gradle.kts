//pluginManagement {
//    repositories {
//        maven {
//            name = "PlanetRealmsPackages"
//            url = uri("https://maven.pkg.github.com/PlanetRealms/PRJavaConventions")
//            credentials {
//                username = providers.gradleProperty("gpr.user")
//                    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
//                    .orNull
//                password = providers.gradleProperty("gpr.key")
//                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
//                    .orNull
//            }
//        }
//        gradlePluginPortal()
//        mavenCentral()
//    }
//}
// FIXME REMOVE THIS
pluginManagement {
    includeBuild("../PRJavaConventions")

    repositories {
        maven {
            name = "PlanetRealmsPackages"
            url = uri("https://maven.pkg.github.com/PlanetRealms/PRJavaConventions")
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
                    .orNull
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                    .orNull
            }
        }

        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "PRCommons"
