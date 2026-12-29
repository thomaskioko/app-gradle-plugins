package sample.example

import com.arkivanov.decompose.ComponentContext
import com.thomaskioko.tvmaniac.navigation.NavRoute
import dev.zacsweers.metro.Inject
import io.github.thomaskioko.codegen.annotations.DestinationKind
import io.github.thomaskioko.codegen.annotations.NavDestination
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

abstract class ExampleScope private constructor()

@Serializable
data object ExampleRoute : NavRoute {
    fun serializer(): KSerializer<ExampleRoute> = error("Not used by the build benchmark")
}

@Inject
@NavDestination(
    route = ExampleRoute::class,
    parentScope = ExampleScope::class,
    kind = DestinationKind.SCREEN,
)
class ExamplePresenter(componentContext: ComponentContext) : ComponentContext by componentContext

fun response(): Int = sample.example.second.exposed()
