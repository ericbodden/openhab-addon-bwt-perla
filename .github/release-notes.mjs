// Prints the section of a version from CHANGELOG.md, for the text of its release: node release-notes.mjs 2.0.0
import { readFileSync } from "node:fs";

export const notesOf = (changelog, version) => {
    const lines = changelog.split("\n"), from = lines.indexOf(`## ${version}`);
    if (from < 0) return "";
    const length = lines.slice(from + 1).findIndex((l) => l.startsWith("## "));
    return lines.slice(from + 1, length < 0 ? undefined : from + 1 + length).join("\n").trim();
};

if (process.argv[2]) {
    const notes = notesOf(readFileSync(new URL("../CHANGELOG.md", import.meta.url), "utf8"), process.argv[2]);
    if (!notes) {
        console.error(`CHANGELOG.md has no section "## ${process.argv[2]}"`);
        process.exit(1);
    }
    console.log(notes);
}
