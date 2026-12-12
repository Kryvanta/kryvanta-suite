// Versions apply only when this repo builds on its own; host apps supply their own AGP and Kotlin.
plugins {
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}
