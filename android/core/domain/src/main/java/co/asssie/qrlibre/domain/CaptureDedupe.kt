package co.asssie.qrlibre.domain
/**
 * The rule that tells a repeated notification callback from a new capture.
 *
 * A notification listener may receive `onNotificationPosted` more than once for
 * a single post: the same text with the same post time. Two real payments can
 * also carry identical text, so only text that matches within [windowMs] of the
 * stored time counts as a duplicate; different text never does.
 */
fun isDuplicateCapture(
    existingPackage: String,
    existingTitle: String,
    existingBody: String,
    existingEpochMs: Long,
    packageName: String,
    title: String,
    body: String,
    epochMs: Long,
    windowMs: Long = 3_000,
): Boolean {
    if (existingPackage != packageName) return false
    if (existingTitle != title) return false
    if (existingBody != body) return false
    val distance = epochMs - existingEpochMs
    // Negating Long.MIN_VALUE would overflow, so that one extreme counts as
    // the largest possible distance.
    val absoluteDistance = when {
        distance == Long.MIN_VALUE -> Long.MAX_VALUE
        distance >= 0 -> distance
        else -> -distance
    }
    return absoluteDistance <= windowMs
}

/**
 * Whether a stored row with the same text and time hides a new notification.
 *
 * An email observation the server has not verified is mirrored with exactly
 * the shape of the provider's own notification. If it blocked that
 * notification, the real, verified payment would never be stored and the
 * owner would only see the "Sin verificar" copy, so such a row never counts as
 * a duplicate. Every other row still does.
 */
fun blocksDuplicateNotification(existingSource: CaptureSource, existingVerified: Boolean): Boolean =
    !(existingSource == CaptureSource.EMAIL && !existingVerified)
