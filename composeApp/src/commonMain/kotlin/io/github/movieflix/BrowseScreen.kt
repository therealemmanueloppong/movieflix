package io.github.movieflix

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private enum class Filter(val label: String) {
    All("All"), Liked("Rated 7.0+"), NotLiked("Below 7.0"), HeldOut("Never seen in training")
}

private fun votesText(votes: Int): String = when {
    votes >= 1_000_000 -> "${votes / 100_000 / 10.0}M votes"
    votes >= 1_000 -> "${votes / 1_000}K votes"
    else -> "$votes votes"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(predictor: Predictor, movies: List<Movie>, onTry: (Movie) -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(Filter.All) }
    val threshold = predictor.model.metrics.threshold

    // Predicting 3,000 titles is cheap, so do it once per list instead of per row.
    val predicted = remember(predictor, movies) {
        movies.map { it to predictor.predict(it.genres, it.runtime, it.year).probability }
    }
    val shown = remember(query, filter, predicted) {
        val q = query.trim().lowercase()
        predicted.filter { (m, _) ->
            (q.isEmpty() || m.title.lowercase().contains(q) || m.genres.any { it.lowercase().contains(q) } || m.year.toString() == q) &&
                when (filter) {
                    Filter.All -> true
                    Filter.Liked -> m.rating >= threshold
                    Filter.NotLiked -> m.rating < threshold
                    Filter.HeldOut -> m.heldOut
                }
        }
    }
    val rightCount = shown.count { (m, p) -> (p >= 0.5) == (m.rating >= threshold) }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search title, genre or year") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in Filter.entries) FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
            Text(
                if (shown.isEmpty()) "No movies match." else "${shown.size} movies, model right on ${rightCount} (${percent(rightCount.toDouble() / shown.size)}). Tap one to load it into the predictor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { (m, _) -> "${m.title}|${m.year}|${m.votes}" }) { (movie, p) ->
                    MovieCard(movie, p, threshold, onClick = { onTry(movie) })
                }
            }
        }
    }
}

@Composable
private fun MovieCard(movie: Movie, probability: Double, threshold: Double, onClick: () -> Unit) {
    val actualGood = movie.rating >= threshold
    val right = (probability >= 0.5) == actualGood
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${movie.title} (${movie.year})", fontWeight = FontWeight.SemiBold)
                Text(
                    "${movie.genres.joinToString(", ")}  -  ${movie.runtime} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "IMDb ${movie.rating}  -  ${votesText(movie.votes)}" + if (movie.heldOut) "  -  held out" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Predicted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(percent(probability), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (right) "correct" else "missed",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (right) Good else Bad,
                )
            }
        }
    }
}
