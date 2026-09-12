package io.github.farprince.rsvpreader.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring

/**
 * The Material 3 Expressive motion spec, applied by hand to this app's own animations.
 *
 * Material3 1.4.0 ships these exact spring constants internally
 * (`androidx.compose.material3.tokens.ExpressiveMotionTokens`, used by `MotionScheme.expressive()`),
 * but both that type and the `MaterialExpressiveTheme`/`MaterialTheme(motionScheme = ...)` entry
 * points that would consume it are still `internal` in this stable release -- see the comment on
 * the material3 dependency in app/build.gradle.kts. Mirroring the constants here still gives every
 * animation actually written in this app (press feedback, list placement, icon morphs, pop
 * transitions) the real Expressive feel, just without a theme-wide switch.
 *
 * "Spatial" specs are for animations that move or resize something (position, scale, size);
 * "effects" specs are for non-spatial ones (color, alpha) and intentionally have no bounce.
 */
object ExpressiveMotion {
    fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)
    fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)
    fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 200f)
    fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1.0f, stiffness = 1600f)
}
