// Run from the Android project root with node tools/ambient/verify.mjs.
import fs from "node:fs"
import assert from "node:assert/strict"
import { base, read, local, media, sha256, etag } from "./library.mjs"
import { setTimeout as wait } from "node:timers/promises"

const main = "app/src/main/"
const audio = read("audio")
const art = read("art")
const graphics = read("graphics")
const counts = { Nature: 60, Beats: 50, Soundtracks: 30, Instruments: 40, Meditation: 25, Places: 30, Noise: 15 }
assert.equal(audio.length, 250)
for (const [category, count] of Object.entries(counts))
    assert.equal(audio.filter(row => row.category === category).length, count, category)
assert.equal(new Set(audio.map(row => row.sha256)).size, audio.length, "Duplicate audio file")
assert.equal(new Set(audio.map(row => row.name)).size, audio.length, "Duplicate display name")
const imported = audio.filter(row => row.version === 2)
assert.equal(imported.length, 204)
assert.equal(new Set(imported.map(row => row.source)).size, imported.length, "Reused source")
for (const row of imported) {
    assert.equal(row.licenseUrl, "https://creativecommons.org/publicdomain/zero/1.0/")
    assert.match(row.source, /^https:\/\/(freemusicarchive\.org\/music|freesound\.org\/people)\//)
    assert(row.crossfadeMs >= 0 && row.crossfadeMs < row.durationMs / 2)
    assert(row.sourceStartMs >= 0)
}
for (const group of [audio, art, graphics]) {
    assert.equal(group.length, new Set(group.map(row => row.id)).size)
    for (const row of group) {
        for (const key of ["id", "creator", "source", "license", "attribution", "modifications"])
            assert(row[key], row.id + " needs " + key)
        if (row.license.startsWith("CC")) assert.match(row.licenseUrl, /^https:\/\/creativecommons.org\//)
    }
}
const files = media()
assert.equal(files.length, 472)
assert.equal(new Set(files.map(row => row.path)).size, files.length)
const haveBackup = fs.existsSync(local)
for (const file of files) {
    assert(file.bytes > 0)
    assert.match(file.sha256, /^[a-f0-9]{64}$/)
    if (haveBackup) {
        const bytes = fs.readFileSync(local + file.path)
        assert.equal(bytes.length, file.bytes, file.path)
        assert.equal(sha256(bytes), file.sha256, file.path)
    }
}
for (const row of audio) {
    assert.equal(row.resource, "ambient_" + row.id + ".ogg")
    assert.doesNotMatch([row.license, row.creator, row.composition].join(" "), /OpenAI|generated audio|AI.generated/i)
    assert.equal(row.downloadUrl, base + "audio/" + row.resource)
    assert(row.durationMs > 6000 && row.peakDb < -3.5 && row.lufs > -40)
    assert(row.loopStartMs === 0 && row.loopEndMs === row.durationMs)
    assert(row.defaultVolume > 0 && row.defaultVolume <= 1)
    assert([...graphics, ...art].some(item => item.id === row.artwork))
    if (row.category === "Noise") assert.equal(row.artwork, "canvas/" + row.id)
    if (row.category === "Beats") assert(row.bpm > 0 && (row.key || row.bpmEstimated))
}
for (const row of art) {
    const video = row.id.endsWith("_motion")
    const name = "ambient_" + row.id.replace(/_motion$/, "") + (video ? ".mp4" : ".webp")
    assert.equal(row.downloadUrl, base + (video ? "motion/" : "art/") + name)
}
for (const folder of ["raw", "drawable-nodpi"])
    for (const name of fs.readdirSync(main + "res/" + folder))
        assert(!name.startsWith("ambient_"), "Unexpected bundled media: " + name)
console.log("Verified " + audio.length + " audio entries and " + art.length + " artwork entries plus " + graphics.length + " native graphics.")
console.log(Math.round(audio.reduce((ms, row) => ms + row.durationMs, 0) / 60000) + " minutes of streaming audio.")
if (haveBackup) console.log("All local media checksums match.")

if (process.argv.includes("--online")) {
    const credits = await fetch(base + "credits.json", { redirect: "error" })
    assert.equal(credits.status, 200)
    const published = await credits.json()
    assert.deepEqual(new Set(published.map(row => row.url)), new Set(files.map(file => base + file.path)))
    const queue = files.values()
    let verified = 0
    await Promise.all(Array.from({ length: 6 }, async () => {
        for (const file of queue) {
            for (let attempt = 0; ; attempt++) {
                try {
                    const response = await fetch(base + file.path, {
                        method: "HEAD", redirect: "error", signal: AbortSignal.timeout(20000),
                    })
                    assert.equal(response.status, 200, file.path)
                    assert.equal(response.headers.get("content-type").split(";")[0], file.type, file.path)
                    assert.equal(Number(response.headers.get("content-length")), file.bytes, file.path)
                    assert.equal(response.headers.get("accept-ranges"), "bytes", file.path)
                    if (haveBackup) assert.equal(response.headers.get("etag"), etag(fs.readFileSync(local + file.path)), file.path)
                    if (++verified % 100 === 0) console.log(verified, "objects checked")
                    break
                } catch (error) {
                    if (attempt >= 3) throw error
                    await wait(1000 * 2 ** attempt)
                }
            }
        }
    }))
    console.log("Verified anonymous access, lengths, MIME types and range support for", verified, "objects.")
}
