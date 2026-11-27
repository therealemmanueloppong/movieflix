package io.github.movieflix

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

data class Movie(
    val title: String,
    val year: Int,
    val runtime: Int,
    val genres: List<String>,
    val rating: Double,
    val votes: Int,
    /** true if the model never saw this title while training (held-out test split). */
    val heldOut: Boolean,
)

/** movies.json is a compact array of arrays: [title, year, runtime, "G1|G2", rating, votes, heldOut]. */
fun parseMovies(text: String): List<Movie> =
    Json.parseToJsonElement(text).jsonArray.map { row ->
        val r: JsonArray = row.jsonArray
        Movie(
            title = r[0].jsonPrimitive.content,
            year = r[1].jsonPrimitive.int,
            runtime = r[2].jsonPrimitive.int,
            genres = r[3].jsonPrimitive.content.split("|"),
            rating = r[4].jsonPrimitive.double,
            votes = r[5].jsonPrimitive.int,
            heldOut = r[6].jsonPrimitive.int == 1,
        )
    }
