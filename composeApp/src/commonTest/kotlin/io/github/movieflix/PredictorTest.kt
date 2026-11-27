package io.github.movieflix

import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PredictorTest {
    private val predictor = Predictor.fromJson(MODEL_JSON)
    private val golden = Json.parseToJsonElement(GOLDEN_JSON).jsonObject

    @Test
    fun matchesPythonGoldenOutputs() {
        val tolerance = golden.getValue("tolerance").jsonPrimitive.double
        val cases = golden.getValue("cases").jsonArray
        assertTrue(cases.size >= 40, "expected the full golden set, got ${cases.size}")
        for (case in cases) {
            val c = case.jsonObject
            val genres = c.getValue("genres").jsonArray.map { it.jsonPrimitive.content }
            val runtime = c.getValue("runtime").jsonPrimitive.int
            val year = c.getValue("year").jsonPrimitive.int
            val expected = c.getValue("probability").jsonPrimitive.double
            val actual = predictor.predict(genres, runtime, year).probability
            assertTrue(
                abs(actual - expected) <= tolerance,
                "genres=$genres runtime=$runtime year=$year expected=$expected actual=$actual",
            )
        }
    }

    @Test
    fun factorsAreSortedByStrengthAndSumToTheLogit() {
        val p = predictor.predict(listOf("Drama", "Horror"), 150, 1975)
        val strengths = p.factors.map { abs(it.weight) }
        assertEquals(strengths.sortedDescending(), strengths)
        val logit = predictor.model.intercept + p.factors.sumOf { it.weight }
        assertTrue(abs(Predictor.sigmoid(logit) - p.probability) < 1e-12)
    }

    @Test
    fun runtimeBinBoundaries() {
        assertEquals("under 80 min", predictor.runtimeBinOf(79).label)
        assertEquals("80-94 min", predictor.runtimeBinOf(80).label)
        assertEquals("140+ min", predictor.runtimeBinOf(300).label)
    }

    @Test
    fun yearsOutsideTheTrainingRangeAreClamped() {
        assertEquals(1920, predictor.decadeOf(1850))
        assertEquals(2020, predictor.decadeOf(2031))
        assertEquals(1990, predictor.decadeOf(1999))
    }

    @Test
    fun parsesTheMovieListFormat() {
        val movies = parseMovies("""[["The Test",1999,120,"Drama|Crime",8.5,12345,1]]""")
        val m = movies.single()
        assertEquals("The Test", m.title)
        assertEquals(listOf("Drama", "Crime"), m.genres)
        assertTrue(m.heldOut)
    }
}
