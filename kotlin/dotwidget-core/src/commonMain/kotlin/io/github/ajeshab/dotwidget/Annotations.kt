package io.github.ajeshab.dotwidget

import kotlinx.serialization.SerialInfo

// Constraint annotations read by the JSON schema generator (schema/JsonSchemaGenerator.kt).
// The validator enforces the same numbers through [Limits], so the published schema and the
// checks every platform runs cannot drift apart.

@SerialInfo
@Target(AnnotationTarget.PROPERTY)
annotation class Range(val min: Int, val max: Int)

@SerialInfo
@Target(AnnotationTarget.PROPERTY)
annotation class Pattern(val regex: String)

@SerialInfo
@Target(AnnotationTarget.PROPERTY)
annotation class MaxLen(val max: Int)

@SerialInfo
@Target(AnnotationTarget.PROPERTY)
annotation class MaxItems(val max: Int)

@SerialInfo
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.CLASS)
annotation class Doc(val text: String)
