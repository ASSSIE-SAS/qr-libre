package co.asssie.qrlibre.domain

/**
 * How long a payment announced on one channel (notification, email or
 * receipt) stays paired with the same amount arriving on another channel.
 * Long enough for a bank email to land, short enough not to hide a sale.
 */
const val ANNOUNCEMENT_PAIRING_WINDOW_MS = 120_000L
