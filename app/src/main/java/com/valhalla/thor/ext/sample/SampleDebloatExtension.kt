package com.valhalla.thor.ext.sample

import com.valhalla.thor.extension.api.DebloatExtension
import com.valhalla.thor.extension.api.ExtensionDebloatItem

class SampleDebloatExtension : DebloatExtension {
    override val name: String = "Samsung Bloatware Recommendations"
    override val description: String = "Provides community recommendations for debloating Samsung Galaxy devices safely."
    override val version: String = "1.0.0"
    override val author: String = "Thor Community"
    override val targetManufacturer: String = "samsung"

    override fun getDebloatItems(): List<ExtensionDebloatItem> {
        return listOf(
            ExtensionDebloatItem(
                packageName = "com.samsung.android.bixby.agent",
                recommendation = "recommended",
                description = "Bixby Voice Assistant agent. Safe to disable if you do not use Bixby."
            ),
            ExtensionDebloatItem(
                packageName = "com.sec.android.app.sbrowser",
                recommendation = "advanced",
                description = "Samsung Internet Browser. Can be disabled if using Chrome or another browser."
            ),
            ExtensionDebloatItem(
                packageName = "com.samsung.android.spay",
                recommendation = "expert",
                description = "Samsung Pay framework. Disabling this will prevent using Samsung Pay features."
            )
        )
    }
}
