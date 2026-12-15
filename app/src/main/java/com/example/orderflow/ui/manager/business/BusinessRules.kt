package com.example.orderflow.ui.manager.business

import com.example.orderflow.data.remote.api.CustomerInput
import java.time.LocalDate
import java.time.ZoneId

internal fun customerInput(name:String,phone:String,address:String,notes:String):CustomerInput? = CustomerInput(name.trim(),phone.trim(),address.trim(),notes.trim()).takeIf { it.fullName.length in 1..200 && it.phone.length in 1..30 && it.address.length in 1..1000 && it.notes.length <= 5000 }
internal fun reportRange(from:String,to:String,zone:ZoneId=ZoneId.systemDefault()):Pair<String,String>? = runCatching {
    val a=LocalDate.parse(from);val b=LocalDate.parse(to);require(!b.isBefore(a) && !b.isAfter(a.plusDays(365)))
    a.atStartOfDay(zone).toOffsetDateTime().toString() to b.plusDays(1).atStartOfDay(zone).toOffsetDateTime().toString()
}.getOrNull()
