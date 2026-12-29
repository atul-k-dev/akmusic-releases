// Run from the native project. Upload only the versioned assets in the two manifests.
// Never overwrite a published file or change any policies on an existing bucket.
import fs from "node:fs"
import { setTimeout as wait } from "node:timers/promises"
import { base, bucket, contentTypes, etag, local, media, origin, read, release, sha256 } from "./library.mjs"

const apply = process.argv.includes("--publish")
const key = process.env.SUPABASE_SERVICE_ROLE_KEY
const api = origin + "/storage/v1"
const items = media()
if (items.length !== 472 || new Set(items.map(x => x.path)).size !== items.length)
    throw Error("Unexpected release contents")
for (const item of items) {
    const bytes = fs.readFileSync(local + item.path)
    if (bytes.length !== item.bytes || sha256(bytes) !== item.sha256)
        throw Error("Local media mismatch: " + item.path)
}
const credits = Buffer.from(JSON.stringify([...read("audio"), ...read("art")].map(row => ({
    url: row.downloadUrl, name: row.name, title: row.title, creator: row.creator, source: row.source,
    license: row.license, licenseUrl: row.licenseUrl, attribution: row.attribution,
    modifications: row.modifications, sampleCredit: row.sampleCredit, sampleLicenseUrls: row.sampleLicenseUrls,
}))))
const attribution = { path: "credits.json", type: contentTypes.json, bytes: credits.length, sha256: sha256(credits) }
console.log(items.length, "media files and credits for", base, items.reduce((n, x) => n + x.bytes, credits.length), "bytes")
if (!apply) process.exit(0)
if (!key || process.env.SUPABASE_URL !== origin) throw Error("Expected AKMusic server storage environment")

async function request(path, method, body, headers = {}) {
    return fetch(api + path, { method, body, redirect: "error", signal: AbortSignal.timeout(90000),
        headers: { apikey: key, Authorization: "Bearer " + key, ...headers } })
}

const available = await request("/bucket", "GET")
if (!available.ok) throw Error("Bucket lookup failed: " + available.status)
const existing = (await available.json()).find(x => x.id === bucket)
if (!existing) {
    const response = await request("/bucket", "POST", JSON.stringify({
        name: bucket, id: bucket, public: true, file_size_limit: 6 * 1024 * 1024,
        allowed_mime_types: Object.values(contentTypes),
    }), { "Content-Type": "application/json" })
    if (!response.ok) throw Error("Cannot create Ambient bucket: " + response.status)
} else if (!existing.public) throw Error("Refusing to modify an existing private bucket")

const present = new Map()
for (const folder of ["", "audio/", "art/", "motion/"]) {
    const response = await request("/object/list/" + bucket, "POST",
        JSON.stringify({ prefix: release + "/" + folder, limit: 1000 }), { "Content-Type": "application/json" })
    if (!response.ok) throw Error("Cannot list release: " + response.status)
    for (const item of await response.json()) if (item.id) present.set(folder + item.name, item)
}

async function publish(item) {
    const data = item === attribution ? credits : fs.readFileSync(local + item.path)
    const stored = present.get(item.path)
    if (stored) {
        if (stored.metadata?.size !== item.bytes || stored.metadata?.eTag !== etag(data))
            throw Error("Conflict at " + item.path + ". Choose a new version.")
        return
    }
    for (let attempt = 0; attempt < 4; attempt++) {
        try {
            const r = await request("/object/" + bucket + "/" + release + "/" + item.path, "POST", data, {
                "Content-Type": item.type, "cache-control": "max-age=31536000", "x-upsert": "false",
                "x-metadata": Buffer.from(JSON.stringify({ sha256: item.sha256 })).toString("base64"),
            })
            await r.arrayBuffer()
            if (r.ok) return
            if (r.status !== 429 && r.status < 500) throw Error("Storage returned " + r.status)
        } catch (error) {
            if (attempt === 3 || error.message.startsWith("Storage returned"))
                throw Error(item.path + ": " + error.message)
        }
        await wait(1000 * 2 ** attempt)
    }
    throw Error("Retries exhausted for " + item.path)
}

await publish(attribution)
let done = 0
const queue = items.values()
await Promise.all(Array.from({ length: 5 }, async () => {
    for (const item of queue) {
        await publish(item)
        if (++done % 25 === 0) console.log(done, "of", items.length)
    }
}))
console.log("Published", done, "media files and credits")
