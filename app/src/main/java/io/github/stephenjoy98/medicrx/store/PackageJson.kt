package io.github.stephenjoy98.medicrx.store

import org.json.JSONArray
import org.json.JSONObject

/**
 * A package with its history as text, for the backup. Backups outlive versions of the app: add fields with a default for when
 * they're missing, never rename or drop one. Which reminders came is left out; that's about one phone.
 */
object PackageJson {
    fun write(p: MedPackage, uses: List<Use>): String = JSONObject()
        .put("id", p.id).put("name", p.name).put("ingredients", JSONArray(IngredientConverter().write(p.ingredients)))
        .put("din", p.din).put("upc", p.upc).putOpt("image", p.image)
        .put("size", p.size).put("left", p.left).put("unit", p.unit).put("expiry", p.expiry).put("lot", p.lot)
        .put("codes", p.codes).put("otherNames", p.otherNames).apply { if (p.gone > 0) put("gone", p.gone); if (p.apart > 0) put("apart", p.apart); if (p.most > 0) put("most", p.most); if (p.directions.isNotEmpty()) put("directions", p.directions) }
        .put("lowAt", p.lowAt).put("notes", p.notes).put("createdAt", p.createdAt).put("updatedAt", p.updatedAt)
        .put("uses", JSONArray(uses.map { JSONObject().put("amount", it.amount).put("at", it.at).put("kind", it.kind) }))
        .toString()

    /** What [write] wrote, or null when it can't be read. */
    fun read(json: String): Pair<MedPackage, List<Use>>? = runCatching {
        val o = JSONObject(json)
        val p = MedPackage(
            id = o.getString("id"), name = o.getString("name"),
            ingredients = IngredientConverter().read((o.optJSONArray("ingredients") ?: JSONArray()).toString()),
            din = o.optString("din"), upc = o.optString("upc"), image = o.optString("image").ifEmpty { null },
            size = o.getDouble("size"), left = o.getDouble("left"), unit = o.getString("unit"), expiry = o.getString("expiry"),
            lot = o.optString("lot"), lowAt = o.optDouble("lowAt", 0.0), notes = o.optString("notes"),
            createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"),
            codes = o.optString("codes"), otherNames = o.optString("otherNames"), gone = o.optLong("gone", 0),
            apart = o.optDouble("apart", 0.0), most = o.optDouble("most", 0.0), directions = o.optString("directions"),
        )
        p.expiryDate // Throws if it isn't a date, here rather than in the list.
        val uses = o.optJSONArray("uses") ?: JSONArray()
        p to (0 until uses.length()).map { i -> uses.getJSONObject(i).let { Use(packageId = p.id, amount = it.getDouble("amount"), at = it.getLong("at"), kind = it.optString("kind", Use.USED)) } }
    }.getOrNull()
}
