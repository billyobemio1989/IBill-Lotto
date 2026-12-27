package com.example.domain

import android.content.Context
import java.io.FileNotFoundException
import java.io.InputStream

object CsvDrawParser {
    const val ASSET_FILE_NAME = "pcsodraws.csv"

    fun loadFromAssets(context: Context, assetName: String = ASSET_FILE_NAME): CsvLoadResult {
        return try {
            context.assets.open(assetName).use { stream ->
                parseStream(stream)
            }
        } catch (_: FileNotFoundException) {
            CsvLoadResult.MissingOrInvalid(
                "Historical draw CSV file ($assetName) is missing. Pool generation is stopped because sample or invented data is not allowed."
            )
        } catch (e: Exception) {
            CsvLoadResult.MissingOrInvalid(
                "Unable to read historical draw CSV ($assetName): ${e.message ?: "unknown error"}."
            )
        }
    }

    fun parseStream(inputStream: InputStream): CsvLoadResult {
        val text = inputStream.bufferedReader(Charsets.UTF_8).readText()
        return parseCsvText(text)
    }

    fun parseCsvText(rawText: String): CsvLoadResult {
        val cleanedText = rawText.removePrefix("\uFEFF")
        val lines = cleanedText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.isEmpty()) {
            return CsvLoadResult.MissingOrInvalid(
                "Historical draw CSV file is empty. Pool generation is stopped."
            )
        }

        val headerParts = lines.first().split(",").map { it.trim().uppercase() }
        if (headerParts.size < 3 ||
            headerParts[0] != "LOTTO GAME" ||
            headerParts[1] != "COMBINATIONS" ||
            headerParts[2] != "DRAW DATE"
        ) {
            return CsvLoadResult.MissingOrInvalid(
                "Unexpected CSV header. Expected: LOTTO GAME,COMBINATIONS,DRAW DATE."
            )
        }

        val seenKeys = HashSet<String>()
        val grouped = LottoGame.entries.associateWith { mutableListOf<HistoricalDraw>() }
        var rawRowCount = 0
        var duplicateRowsRemoved = 0

        for (index in 1 until lines.size) {
            val line = lines[index]
            val parts = line.split(",")
            if (parts.size < 3) {
                return CsvLoadResult.MissingOrInvalid(
                    "Malformed row at line ${index + 1}: expected 3 columns."
                )
            }

            val game = LottoGame.fromCsvName(parts[0])
                ?: return CsvLoadResult.MissingOrInvalid(
                    "Unknown game name at line ${index + 1}: '${parts[0].trim()}'."
                )

            val drawDate = SimpleDate.parseCsvDate(parts[2])
                ?: return CsvLoadResult.MissingOrInvalid(
                    "Invalid draw date at line ${index + 1}: '${parts[2].trim()}'."
                )

            val rawNums = parts[1].trim().split("-")
            if (rawNums.size != LottoGame.WINNING_COUNT) {
                return CsvLoadResult.MissingOrInvalid(
                    "Expected 6 numbers at line ${index + 1}, got ${rawNums.size}."
                )
            }

            val parsedNums = rawNums.map { token ->
                token.trim().toIntOrNull()
                    ?: return CsvLoadResult.MissingOrInvalid(
                        "Invalid number '$token' at line ${index + 1}."
                    )
            }

            if (parsedNums.any { it !in 1..game.maxNumber } || parsedNums.toSet().size != LottoGame.WINNING_COUNT) {
                return CsvLoadResult.MissingOrInvalid(
                    "Out-of-range or duplicate numbers at line ${index + 1} for ${game.shortLabel}."
                )
            }

            rawRowCount++
            val sortedNums = parsedNums.sorted()
            val dedupKey = "${game.gameKey}|${drawDate.toIsoString()}|${sortedNums.joinToString("-")}"
            if (!seenKeys.add(dedupKey)) {
                duplicateRowsRemoved++
                continue
            }

            grouped.getValue(game).add(
                HistoricalDraw(
                    game = game,
                    drawDate = drawDate,
                    numbersSorted = sortedNums,
                    bitMask = PoolGenerator.toBitMask(sortedNums),
                )
            )
        }

        val sortedByGame = grouped.mapValues { (_, list) ->
            list.sortedBy { it.drawDate }
        }

        val missingGames = LottoGame.entries.filter { sortedByGame.getValue(it).isEmpty() }
        if (missingGames.isNotEmpty()) {
            val names = missingGames.joinToString(", ") { it.shortLabel }
            return CsvLoadResult.MissingOrInvalid(
                "Missing historical draw data for game(s): $names."
            )
        }

        return CsvLoadResult.Success(
            drawsByGame = sortedByGame,
            rawRowCount = rawRowCount,
            duplicateRowsRemoved = duplicateRowsRemoved,
        )
    }
}
