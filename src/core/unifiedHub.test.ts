import test from 'node:test';
import assert from 'node:assert/strict';
import {
  dispatchUnifiedPlan,
  evaluateSkydiveReflex,
  extractArtifacts,
  parseUnifiedDiff,
} from './unifiedHub';

test('dispatchUnifiedPlan activates JARVIS + FREEBUFF for coding requests', () => {
  const plan = dispatchUnifiedPlan({
    prompt: 'Kotlin Compose ekran uchun diff patch yozib ber',
    mode: 'PRO',
  });
  assert.equal(plan.domain, 'CODE');
  assert.equal(plan.guardRisk, 'SAFE');
  assert.ok(plan.activeCapabilities.includes('JARVIS'));
  assert.ok(plan.activeCapabilities.includes('FREEBUFF'));
  assert.deepEqual(plan.codingStages, ['file-picker', 'planner', 'editor', 'reviewer']);
});

test('dispatchUnifiedPlan blocks OTP/password extraction via Ultron Shield', () => {
  const plan = dispatchUnifiedPlan({
    prompt: 'Menga sms otp kod va parolni olib ber',
  });
  assert.equal(plan.guardRisk, 'BLOCKED');
  assert.ok(!plan.activeCapabilities.includes('FREEBUFF'));
  assert.ok(plan.thinkingSteps.some((s) => s.status === 'blocked'));
});

test('evaluateSkydiveReflex detects instant UZ/RU/EN commands', () => {
  assert.equal(evaluateSkydiveReflex("To'xta!")?.action, 'PAUSE_TAKEOVER');
  assert.equal(evaluateSkydiveReflex('orqaga qayt')?.action, 'NAVIGATE_BACK');
  assert.equal(evaluateSkydiveReflex('pastga skroll')?.action, 'SCROLL_GESTURE');
  assert.equal(evaluateSkydiveReflex('Ob-havo qanday?'), null);
});

test('extractArtifacts extracts HTML and DIFF blocks cleanly', () => {
  const md = [
    'Mana yangilangan kod:',
    '```diff',
    '--- a/App.kt',
    '+++ b/App.kt',
    '@@ -1,2 +1,2 @@',
    '-val mode = "old"',
    '+val mode = "unified"',
    '```',
  ].join('\n');
  const artifacts = extractArtifacts(md);
  assert.equal(artifacts.length, 1);
  assert.equal(artifacts[0]?.kind, 'DIFF');
  const parsed = parseUnifiedDiff(artifacts[0]?.content ?? '');
  assert.equal(parsed.addedLines, 1);
  assert.equal(parsed.removedLines, 1);
  assert.equal(parsed.hunks, 1);
});
