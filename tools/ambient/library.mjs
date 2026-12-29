import fs from "node:fs"
import { createHash } from "node:crypto"

export const origin = "https://zxnemprmiumfahvuzyux.supabase.co"
export const bucket = "akmusic-ambient"
export const release = "v1"
export const base = origin + "/storage/v1/object/public/" + bucket + "/" + release + "/"
export const local = "ambient-library/" + release + "/"
export const metadata = "app/src/main/assets/ambient/"
export const read = name => JSON.parse(fs.readFileSync(metadata + name + ".json", "utf8"))
export const sha256 = data => createHash("sha256").update(data).digest("hex")
// Supabase reports the single-part object's quoted MD5 as its HTTP ETag.
export const etag = data => '"' + createHash("md5").update(data).digest("hex") + '"'
export const contentTypes = { ogg: "audio/ogg", webp: "image/webp", mp4: "video/mp4", json: "application/json" }

export function media() {
    return [...read("audio"), ...read("art")].map(row => {
        const path = row.downloadUrl.slice(base.length)
        if (!row.downloadUrl.startsWith(base) || !/^(audio|art|motion)\/ambient_[a-z0-9_]+\.(ogg|webp|mp4)$/.test(path))
            throw Error("Unexpected object path for " + row.id)
        return { path, type: contentTypes[path.split(".").pop()], bytes: row.bytes, sha256: row.sha256 }
    })
}
