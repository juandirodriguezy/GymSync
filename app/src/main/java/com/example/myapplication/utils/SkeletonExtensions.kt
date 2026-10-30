package com.example.myapplication.utils

import android.view.View
import com.facebook.shimmer.ShimmerFrameLayout

/**
 * Muestra u oculta un skeleton con efecto shimmer.
 * Detiene la animación al ocultarlo para no consumir CPU/batería.
 */
fun ShimmerFrameLayout.showSkeleton(show: Boolean) {
    if (show) {
        visibility = View.VISIBLE
        startShimmer()
    } else {
        stopShimmer()
        visibility = View.GONE
    }
}
