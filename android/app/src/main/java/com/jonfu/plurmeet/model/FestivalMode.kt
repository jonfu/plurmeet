package com.jonfu.plurmeet.model

/** Battery vs discovery tradeoff for on-site Festival Mode — mirrors iOS. */
enum class FestivalDutyCycle(
    val title: String,
    val subtitle: String,
    val advertiseSeconds: Double,
    val sleepSeconds: Double,
    val locationDesiredAccuracyMeters: Float,
) {
    Saver(
        title = "Saver",
        subtitle = "Advertise ~2s / sleep ~8s — best battery",
        advertiseSeconds = 2.0,
        sleepSeconds = 8.0,
        locationDesiredAccuracyMeters = 50f,
    ),
    Normal(
        title = "Normal",
        subtitle = "Advertise ~3s / sleep ~5s — balanced",
        advertiseSeconds = 3.0,
        sleepSeconds = 5.0,
        locationDesiredAccuracyMeters = 25f,
    ),
    High(
        title = "High",
        subtitle = "Near-continuous discovery — drains faster",
        advertiseSeconds = 5.0,
        sleepSeconds = 1.0,
        locationDesiredAccuracyMeters = 10f,
    );

    companion object {
        val all = entries
    }
}

enum class NetworkStatus(val label: String) {
    OnlineSync("Online sync"),
    OfflineLocal("Offline local"),
    SearchingNearby("Searching nearby"),
}
