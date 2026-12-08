import Testing
@testable import NomdClient

@Suite struct FormulaTests {
    @Test func plainNumbersAndCalculations() {
        #expect(Formula.evaluate("12") == 12)
        #expect(Formula.evaluate("2,5") == 2.5)
        #expect(Formula.evaluate("144/30") == 4.8)
        #expect(Formula.evaluate("3*60") == 180)
        #expect(Formula.evaluate("3 × 60") == 180)
        #expect(Formula.evaluate("(250-12)/2") == 119)
        #expect(Formula.evaluate("2,5*4") == 10)
        #expect(Formula.evaluate("1+2*3") == 7)
        #expect(Formula.evaluate("-5+10") == 5)
        #expect(Formula.evaluate("10−4") == 6)
        #expect(Formula.evaluate("100÷4") == 25)
    }

    @Test func whatIsNotANumber() {
        #expect(Formula.evaluate("") == nil)
        #expect(Formula.evaluate("144/") == nil)
        #expect(Formula.evaluate("1/0") == nil)
        #expect(Formula.evaluate("(2+3") == nil)
        #expect(Formula.evaluate("abc") == nil)
        #expect(Formula.evaluate("1,2,3") == nil)
    }

    @Test func aCalculationIsTold() {
        #expect(!Formula.isCalculation("12,5"))
        #expect(!Formula.isCalculation("-3"))
        #expect(Formula.isCalculation("3*60"))
        #expect(Formula.isCalculation("144/30"))
    }
}
