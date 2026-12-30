import assert from "node:assert/strict";
import { test } from "node:test";
import { notesOf } from "../.github/release-notes.mjs";

test("a release gets the section of its version", () => {
    const text = "# Changelog\n\n## 2.0.0\n\n### New\n\n- a\n\n## 1.0.0\n\n- b\n";
    assert.equal(notesOf(text, "2.0.0"), "### New\n\n- a");
    assert.equal(notesOf(text, "1.0.0"), "- b");
    assert.equal(notesOf(text, "2.0"), "");
});
