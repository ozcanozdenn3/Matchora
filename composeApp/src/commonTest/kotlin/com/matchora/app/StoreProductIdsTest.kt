package com.matchora.app

import com.matchora.app.data.storeQueryIds
import kotlin.test.Test
import kotlin.test.assertEquals

class StoreProductIdsTest {
    @Test
    fun googlePlaySubscriptionsAreAskedForByTheirProductPart() {
        assertEquals(listOf("tkn_50", "pro_monthly", "pro_yearly"), storeQueryIds(listOf("tkn_50", "pro_monthly:monthly", "pro_yearly:yearly")))
    }

    @Test
    fun appStoreIdsAreAskedForUnchanged() {
        val ids = listOf("com.ozdentech.matchora.tkn_50", "com.ozdentech.matchora.pro_monthly")
        assertEquals(ids, storeQueryIds(ids))
    }
}
