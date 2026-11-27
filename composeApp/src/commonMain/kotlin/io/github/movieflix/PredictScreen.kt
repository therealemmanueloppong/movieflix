package io.github.movieflix

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

fun percent(p: Double): String = "${(p * 100).roundToInt()}%"

/** "x1.9" style odds multiplier for a log-odds weight. */
fun oddsText(weight: Double): String {
    val x = exp(weight)
    val tenths = (x * 10).roundToInt()
    return if (tenths >= 100) "x${tenths / 10}" else "x${tenths / 10}.${tenths % 10}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PredictScreen(predictor: Predictor, inputs: Inputs) {
    val prediction = predictor.predict(inputs.genres, inputs.runtime, inputs.decade)
    val typical = predictor.model.metrics.positiveRate
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Describe a movie", style = MaterialTheme.typography.titleMedium)

            Text("Genres", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (genre in predictor.genreNames) {
                    FilterChip(
                        selected = genre in inputs.genres,
                        onClick = {
                            inputs.genres = if (genre in inputs.genres) inputs.genres - genre else inputs.genres + genre
                        },
                        label = { Text(genre) },
                    )
                }
            }

            Text("Runtime: ${inputs.runtime} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = inputs.runtime.toFloat(),
                onValueChange = { inputs.runtime = it.roundToInt() },
                valueRange = 60f..220f,
            )

            Text("Release decade", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (decade in predictor.decadeStarts) {
                    FilterChip(
                        selected = inputs.decade == decade,
                        onClick = { inputs.decade = decade },
                        label = { Text("${decade}s") },
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Chance of a ${predictor.model.metrics.threshold} or higher IMDb rating", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        percent(prediction.probability),
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (prediction.probability >= 0.5) Good else MaterialTheme.colorScheme.primary,
                    )
                    LinearProgressIndicator(
                        progress = { prediction.probability.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                        color = if (prediction.probability >= 0.5) Good else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Text(
                        "A random movie in the data set has a ${percent(typical)} chance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text("What pushed it up or down", style = MaterialTheme.typography.titleMedium)
            val maxWeight = prediction.factors.maxOfOrNull { abs(it.weight) }?.coerceAtLeast(0.01) ?: 1.0
            for (factor in prediction.factors) FactorRow(factor, maxWeight)
            Text(
                "Bars show each feature's effect on the odds. Decade and runtime are compared with the average movie.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FactorRow(factor: Factor, maxWeight: Double) {
    val up = factor.weight >= 0
    val fraction = (abs(factor.weight) / maxWeight).toFloat().coerceIn(0.02f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(factor.label, style = MaterialTheme.typography.bodyMedium)
            Text(
                (if (up) "up " else "down ") + oddsText(factor.weight),
                style = MaterialTheme.typography.bodyMedium,
                color = if (up) Good else Bad,
            )
        }
        // Centre line; the bar grows right for "up" and left for "down".
        Row(Modifier.fillMaxWidth().height(10.dp)) {
            Box(Modifier.weight(1f).height(10.dp), contentAlignment = Alignment.CenterEnd) {
                if (!up) Box(Modifier.fillMaxWidth(fraction).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Bad))
            }
            Box(Modifier.width(2.dp).height(10.dp).background(MaterialTheme.colorScheme.outline))
            Box(Modifier.weight(1f).height(10.dp), contentAlignment = Alignment.CenterStart) {
                if (up) Box(Modifier.fillMaxWidth(fraction).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Good))
            }
        }
    }
}
