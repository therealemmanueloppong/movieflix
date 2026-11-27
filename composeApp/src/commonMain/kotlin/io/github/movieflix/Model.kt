package io.github.movieflix

import kotlin.math.abs
import kotlin.math.exp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RuntimeBin(val label: String, val min: Int, val max: Int, val weight: Double)

@Serializable
data class Metrics(
    val seed: Int,
    val titles: Int,
    val trainTitles: Int,
    val testTitles: Int,
    val positiveRate: Double,
    val accuracy: Double,
    val baselineAccuracy: Double,
    val rocAuc: Double,
    val logLoss: Double,
    val baselineLogLoss: Double,
    val minVotes: Int,
    val threshold: Double,
)

/** The trained logistic regression, exactly as exported by model/train.py. */
@Serializable
data class ModelData(
    val intercept: Double,
    val genres: Map<String, Double>,
    val decades: Map<String, Double>,
    val runtimeBins: List<RuntimeBin>,
    val yearMin: Int,
    val yearMax: Int,
    val metrics: Metrics,
)

/** One feature that moved the prediction, in log-odds. Positive pushes toward "well rated". */
data class Factor(val label: String, val weight: Double)

data class Prediction(val probability: Double, val factors: List<Factor>)

class Predictor(val model: ModelData) {

    val genreNames: List<String> = model.genres.keys.sorted()
    val decadeStarts: List<Int> = model.decades.keys.map { it.toInt() }.sorted()

    fun decadeOf(year: Int): Int = year.coerceIn(model.yearMin, model.yearMax) / 10 * 10

    fun runtimeBinOf(minutes: Int): RuntimeBin =
        model.runtimeBins.firstOrNull { minutes in it.min..it.max } ?: model.runtimeBins.last()

    /** Same maths as the Python side: sigmoid(intercept + sum of the active one-hot weights). */
    fun predict(genres: Collection<String>, runtimeMinutes: Int, year: Int): Prediction {
        val factors = ArrayList<Factor>()
        for (genre in genres.toSet().sorted()) {
            val w = model.genres[genre] ?: continue
            factors += Factor(genre, w)
        }
        val decade = decadeOf(year)
        factors += Factor("${decade}s", model.decades.getValue(decade.toString()))
        val bin = runtimeBinOf(runtimeMinutes)
        factors += Factor("${bin.label} runtime", bin.weight)

        val logit = model.intercept + factors.sumOf { it.weight }
        return Prediction(sigmoid(logit), factors.sortedByDescending { abs(it.weight) })
    }

    companion object {
        fun sigmoid(z: Double): Double = 1.0 / (1.0 + exp(-z))

        private val json = Json { ignoreUnknownKeys = true }

        fun fromJson(text: String): Predictor = Predictor(json.decodeFromString(ModelData.serializer(), text))
    }
}
