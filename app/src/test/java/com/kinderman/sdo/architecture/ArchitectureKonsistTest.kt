package com.kinderman.sdo.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withAnnotationNamed
import com.lemonappdev.konsist.api.ext.list.withPackage
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/**
 * Architectural guardrails derived from docs/engineering/ARCHITECTURE.md and AGENTS.md.
 * Runs as a fast JVM unit test without Android/Firebase runtime dependencies.
 */
class ArchitectureKonsistTest {

    private val productionScope = Konsist.scopeFromProduction()

    @Test
    fun `domain layer has zero Android or Firebase imports`() {
        productionScope
            .files
            .withPackage("com.kinderman.sdo.domain..")
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("android.") ||
                        imp.name.startsWith("androidx.") ||
                        imp.name.startsWith("com.google.firebase.")
                }
            }
    }

    @Test
    fun `presentation layer uses Sdo design-system contracts instead of raw Material3 controls`() {
        val forbiddenImports = setOf(
            "androidx.compose.material3.Button",
            "androidx.compose.material3.OutlinedButton",
            "androidx.compose.material3.TextButton",
            "androidx.compose.material3.IconButton",
            "androidx.compose.material3.Card",
            "androidx.compose.material3.Switch",
            "androidx.compose.material3.RadioButton",
            "androidx.compose.material3.NavigationRailItem",
            "androidx.compose.foundation.clickable",
        )

        productionScope
            .files
            .withPackage("com.kinderman.sdo.presentation..")
            .assertFalse { file ->
                file.imports.any { it.name in forbiddenImports }
            }
    }

    @Test
    fun `presentation layer does not import data internals, Room, or Firebase directly`() {
        productionScope
            .files
            .withPackage("com.kinderman.sdo.presentation..")
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("com.kinderman.sdo.data.") ||
                        imp.name.startsWith("androidx.room.") ||
                        imp.name.startsWith("com.google.firebase.")
                }
            }
    }

    @Test
    fun `ui design-system layer does not depend on presentation or data layers`() {
        productionScope
            .files
            .withPackage("com.kinderman.sdo.ui..")
            .assertFalse { file ->
                file.imports.any { imp ->
                    imp.name.startsWith("com.kinderman.sdo.presentation.") ||
                        imp.name.startsWith("com.kinderman.sdo.data.")
                }
            }
    }

    @Test
    fun `ViewModels reside in presentation and expose no public suspend functions`() {
        productionScope
            .classes()
            .filter { cls ->
                cls.parents().any { it.name == "ViewModel" || it.name == "AndroidViewModel" }
            }
            .assertTrue { cls ->
                val inPresentation = cls.packagee?.name?.startsWith("com.kinderman.sdo.presentation") == true
                val hasNoPublicSuspendFunctions = cls.functions(includeNested = false).none { fn ->
                    fn.hasSuspendModifier && (fn.hasPublicOrDefaultModifier)
                }
                inPresentation && hasNoPublicSuspendFunctions
            }
    }

    @Test
    fun `production code avoids hardcoded Dispatchers outside DI`() {
        productionScope
            .files
            .filterNot { it.packagee?.name?.startsWith("com.kinderman.sdo.data.di") == true }
            .assertFalse { file ->
                file.imports.any { it.name == "kotlinx.coroutines.Dispatchers" } ||
                    file.text.contains("Dispatchers.IO") ||
                    file.text.contains("Dispatchers.Default") ||
                    file.text.contains("Dispatchers.Main")
            }
    }

    @Test
    fun `Room entities and DAOs reside in data local package`() {
        productionScope
            .classes()
            .withAnnotationNamed("Entity")
            .assertTrue { it.packagee?.name?.startsWith("com.kinderman.sdo.data.local") == true }

        productionScope
            .interfaces()
            .withAnnotationNamed("Dao")
            .assertTrue { it.packagee?.name?.startsWith("com.kinderman.sdo.data.local") == true }
    }
}
