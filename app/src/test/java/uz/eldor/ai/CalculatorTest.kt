package uz.eldor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import uz.eldor.ai.core.common.Calculator

class CalculatorTest {
    private fun eval(e: String) = Calculator.evaluate(e)

    @Test fun basicArithmetic() {
        assertEquals(14.0, eval("2+3*4"), 1e-9)
        assertEquals(20.0, eval("(2+3)*4"), 1e-9)
        assertEquals(-5.0, eval("-(2+3)"), 1e-9)
        assertEquals(2.5, eval("5/2"), 1e-9)
        assertEquals(1.0, eval("7%3"), 1e-9)
    }

    @Test fun powerIsRightAssociative() {
        assertEquals(512.0, eval("2^3^2"), 1e-9)
        assertEquals(625.0, eval("(12.5*4)^2/4"), 1e-9)
    }

    @Test fun functionsAndConstants() {
        assertEquals(12.0, eval("sqrt(144)"), 1e-9)
        assertEquals(1.0, eval("sin(90)"), 1e-9)
        assertEquals(Math.PI, eval("pi"), 1e-9)
        assertEquals(2.0, eval("log(100)"), 1e-9)
    }

    @Test fun localizedSymbols() {
        assertEquals(12.0, eval("3×4"), 1e-9)
        assertEquals(1.5, eval("3÷2"), 1e-9)
        assertEquals(2.5, eval("1,5+1"), 1e-9)
    }

    @Test fun errors() {
        assertThrows(Calculator.CalcException::class.java) { eval("1/0") }
        assertThrows(Calculator.CalcException::class.java) { eval("2+") }
        assertThrows(Calculator.CalcException::class.java) { eval("foo(2)") }
        assertThrows(Calculator.CalcException::class.java) { eval("(1+2") }
        assertThrows(Calculator.CalcException::class.java) { eval("Runtime.exec()") }
    }

    @Test fun formatting() {
        assertEquals("42", Calculator.format(42.0))
        assertEquals("0.333333", Calculator.format(1.0 / 3))
    }
}
