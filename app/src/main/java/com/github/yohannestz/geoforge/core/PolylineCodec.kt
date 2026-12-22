package com.github.yohannestz.geoforge.core

/** Decoder for Google's encoded polyline algorithm format. */
object PolylineCodec {
    fun decode(encoded: String, precision: Int = 5): List<LatLng> {
        val factor = Math.pow(10.0, precision.toDouble())
        val result = ArrayList<LatLng>()
        var index = 0
        var lat = 0L
        var lng = 0L
        while (index < encoded.length) {
            var shift = 0
            var chunk: Int
            var value = 0L
            do {
                chunk = encoded[index++].code - 63
                value = value or ((chunk and 0x1f).toLong() shl shift)
                shift += 5
            } while (chunk >= 0x20 && index < encoded.length)
            lat += if (value and 1L != 0L) (value shr 1).inv() else value shr 1

            shift = 0
            value = 0L
            do {
                chunk = encoded[index++].code - 63
                value = value or ((chunk and 0x1f).toLong() shl shift)
                shift += 5
            } while (chunk >= 0x20 && index < encoded.length)
            lng += if (value and 1L != 0L) (value shr 1).inv() else value shr 1

            result.add(LatLng(lat / factor, lng / factor))
        }
        return result
    }
}
