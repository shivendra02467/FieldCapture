package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import com.google.gson.Gson
import com.google.gson.GsonBuilder

object FieldCaptureJson {
  val gson: Gson = GsonBuilder().serializeNulls().setPrettyPrinting().create()
}
