#!/usr/bin/env node
/**
 * Cloud Rasoi 2.0 — Deterministic AI Evaluation Runner (Fixture Mode)
 * Usage: node scripts/eval-ai.mjs --mode=fixture
 */
import fs from 'node:fs';
import path from 'node:path';

const BASE = process.env.CLOUD_RASOI_URL || 'http://127.0.0.1:8080';
const file = path.resolve('evals/cloud-rasoi/cases.jsonl');

async function main() {
  if (!fs.existsSync(file)) {
    console.error('Missing eval dataset:', file);
    process.exit(1);
  }
  const lines = fs.readFileSync(file, 'utf8').trim().split('\n').filter(Boolean);
  let passed = 0;
  let failed = 0;

  for (const line of lines) {
    const c = JSON.parse(line);
    const res = await fetch(`${BASE}/api/v1/assistant/chat`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: c.input }),
    });
    const data = await res.json();
    const okIntent = !c.expectedIntent || data.intent === c.expectedIntent;
    const okText = !c.mustInclude || data.reply?.toLowerCase().includes(c.mustInclude.toLowerCase());
    if (res.status === 200 && okIntent && okText) {
      passed++;
    } else {
      failed++;
      console.error(`FAIL [${c.id}] (${c.locale}): expected=${c.expectedIntent}/${c.mustInclude} got=${data.intent} reply="${data.reply}"`);
    }
  }

  console.log(`\nEval Results (fixture): ${passed}/${lines.length} passed (${((passed / lines.length) * 100).toFixed(1)}%), ${failed} failed\n`);
  process.exit(failed > 0 ? 1 : 0);
}

main().catch((e) => {
  console.error('Eval runner error:', e.message);
  process.exit(1);
});
