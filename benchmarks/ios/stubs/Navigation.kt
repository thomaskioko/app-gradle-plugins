// The processor resolves these qualified names. This fixture supplies only
// the small API surface that the generated screen bindings consume.
package com.thomaskioko.tvmaniac.navigation

import com.arkivanov.decompose.ComponentContext
import kotlinx.serialization.KSerializer
import kotlin.reflect.KClass

interface NavRoute
interface RootChild
class ScreenDestination<T : Any>(val presenter: T) : RootChild

sealed class NavDestination<R : NavRoute> {
    class Screen<R : NavRoute>(
        val routeClass: KClass<R>,
        val factory: (R, ComponentContext) -> RootChild,
    ) : NavDestination<R>()
}

class NavRouteBinding<T : NavRoute>(val kClass: KClass<T>, val serializer: KSerializer<T>)
