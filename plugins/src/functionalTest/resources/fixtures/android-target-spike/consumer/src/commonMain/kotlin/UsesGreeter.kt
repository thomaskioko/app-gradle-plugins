package com.example.consumer

import com.example.producer.Greeter
import com.example.typed.Typed

public fun greeting(): String = Greeter().greet() + Typed().name()
