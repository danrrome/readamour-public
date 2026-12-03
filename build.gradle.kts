plugins {
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" apply false
}

// Generated files remain inside the project's excluded task directory.
layout.buildDirectory.set(layout.projectDirectory.dir("tmp/android-build/output/root"))
subprojects {
    layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("tmp/android-build/output/$name"))
}
