package com.calnutility.app

import com.calnutility.app.features.calculator.ExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressionEvaluatorTest {

    @Test
    fun basicArithmetic_evaluatesCorrectly() {
        val result = ExpressionEvaluator.evaluate("2+3*4-6/2", radianMode = false).getOrThrow()
        assertEquals(11.0, result, 1e-9)
    }

    @Test
    fun scientificFunctions_degreesMode_evaluatesCorrectly() {
        val sin30 = ExpressionEvaluator.evaluate("sin(30)", radianMode = false).getOrThrow()
        assertEquals(0.5, sin30, 1e-9)

        val fact = ExpressionEvaluator.evaluate("5!", radianMode = false).getOrThrow()
        assertEquals(120.0, fact, 1e-9)
    }

    @Test
    fun divisionByZero_returnsFailure() {
        val res = ExpressionEvaluator.evaluate("10/0", radianMode = false)
        assertTrue(res.isFailure)
    }
}
