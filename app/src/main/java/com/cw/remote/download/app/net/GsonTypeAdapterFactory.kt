package com.cw.remote.download.app.net

import com.google.gson.Gson
import com.google.gson.TypeAdapter
import com.google.gson.TypeAdapterFactory
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import java.io.IOException

class GsonTypeAdapterFactory : TypeAdapterFactory {

    override fun <T : Any?> create(gson: Gson, type: TypeToken<T>): TypeAdapter<T> {
        val adapter = gson.getDelegateAdapter(this, type)
        return object : TypeAdapter<T>() {
            @Throws(IOException::class)
            override fun write(out: JsonWriter, value: T) {
                adapter.write(out, value)
            }

            @Throws(IOException::class)
            override fun read(jr: JsonReader): T? {
                return try {
                    adapter.read(jr)
                } catch (e: Exception) {
                    // 使用 Gson 官方内置的 skipValue() 完整安全地跳过当前异常字段或嵌套结构
                    if (jr.hasNext()) {
                        jr.skipValue()
                    }
                    null
                }
            }
        }
    }
}
