package com.malhaeyo.korean.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class MatcherTest {
    private fun ko(a: String, vararg ref: String) = Matcher.checkKorean(a, ref.toList()).verdict
    private fun en(a: String, vararg ref: String) = Matcher.checkEnglish(a, ref.toList()).verdict

    @Test fun koreanExact() = assertEquals(Verdict.CORRECT, ko("감사합니다", "감사합니다"))
    @Test fun koreanIgnoresSpacingAndPunctuation() = assertEquals(Verdict.CORRECT, ko("화장실어디예요", "화장실 어디예요?"))
    @Test fun koreanMissingYoIsClose() = assertEquals(Verdict.CLOSE, ko("고마워", "고마워요"))
    @Test fun koreanExtraYoIsClose() = assertEquals(Verdict.CLOSE, ko("최고야요", "최고야"))
    @Test fun koreanOneLetterTypoIsClose() = assertEquals(Verdict.CLOSE, ko("안녕하새요", "안녕하세요"))
    @Test fun koreanDifferentWordIsWrong() = assertEquals(Verdict.WRONG, ko("감사합니다", "미안해요"))
    @Test fun koreanShortWordNoTypoAllowance() = assertEquals(Verdict.WRONG, ko("사", "삼"))
    @Test fun koreanAnyAcceptedAnswer() = assertEquals(Verdict.CORRECT, ko("고마워요", "감사합니다", "고마워요"))

    @Test fun englishIgnoresArticlesAndCase() = assertEquals(Verdict.CORRECT, en("The bus stop", "bus stop"))
    @Test fun englishParenthesisOptional() = assertEquals(Verdict.CORRECT, en("one", "one (Sino-Korean)"))
    @Test fun englishContractions() = assertEquals(Verdict.CORRECT, en("I am sorry", "I'm sorry"))
    @Test fun englishSmallTypo() = assertEquals(Verdict.CORRECT, en("restaurent", "restaurant"))
    @Test fun englishBiggerTypoIsClose() = assertEquals(Verdict.CLOSE, en("restraunt", "restaurant"))
    @Test fun englishPleaseOptional() = assertEquals(Verdict.CORRECT, en("receipt", "receipt, please"))
    @Test fun englishToOptional() = assertEquals(Verdict.CORRECT, en("to eat", "eat"))
    @Test fun englishWrong() = assertEquals(Verdict.WRONG, en("left", "right (direction)", "right"))
    @Test fun englishAnyMeaning() = assertEquals(Verdict.CORRECT, en("thanks", "thank you", "thanks"))
}
