package com.krikbuzz.live.predictions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PredictionsTest {
    @Test
    void scoresExactAdjacentAndMissBuckets() {
        assertEquals(10, Predictions.scorePoints("0-5", 0));
        assertEquals(10, Predictions.scorePoints("0-5", 5));
        assertEquals(3, Predictions.scorePoints("0-5", 6));
        assertEquals(0, Predictions.scorePoints("0-5", 11));

        assertEquals(3, Predictions.scorePoints("6-10", 4));
        assertEquals(10, Predictions.scorePoints("6-10", 8));
        assertEquals(3, Predictions.scorePoints("6-10", 14));

        assertEquals(0, Predictions.scorePoints("11+", 3));
        assertEquals(3, Predictions.scorePoints("11+", 9));
        assertEquals(10, Predictions.scorePoints("11+", 18));
    }

    @Test
    void rejectsUnknownBucket() {
        assertThrows(Predictions.InvalidPrediction.class, () -> Predictions.bucketIndex("1-5"));
        assertThrows(Predictions.InvalidPrediction.class, () -> Predictions.scorePoints("invalid", 6));
    }
}
