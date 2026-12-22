import { ToolStep } from '../types/models';

export const CONFIRM_PROMPT_UZ = 'Yuboraymi, janob?';
export const CONFIRM_CALL_PROMPT_UZ = "Qo'ng'iroq qilaymi, janob?";
export const CONFIRM_TIMEOUT_MS = 60_000;

export const DANGEROUS_TOOL_NAMES = new Set([
  'send_sms',
  'make_call',
  'compose_email',
  'share_to_app',
  'send_message',
  'delete_file',
  'delete_memory',
  'clear_memory',
  'make_payment',
  'change_settings',
]);

export const DANGEROUS_ACTION_TYPES = new Set([
  'SMS',
  'CALL',
  'COMPOSE_EMAIL',
  'SETTINGS',
  'SHARE_TEXT',
  'DELETE',
  'PAYMENT',
]);

export const DANGEROUS_APP_ACTIONS = new Set([
  'sms',
  'call',
  'message',
  'email',
  'settings',
  'share',
]);

export function isDangerousStep(step: Pick<ToolStep, 'actionType' | 'actionPayload' | 'toolName' | 'inputSummary'>): boolean {
  const type = (step.actionType ?? '').trim().toUpperCase();
  if (DANGEROUS_ACTION_TYPES.has(type)) return true;

  const tool = step.toolName.trim().toLowerCase();
  if (DANGEROUS_TOOL_NAMES.has(tool)) return true;

  const payload = step.actionPayload ?? '';
  if (type === 'APP_ACTION') {
    try {
      const parsed = JSON.parse(payload);
      const act = String(parsed.action ?? '').toLowerCase();
      if (DANGEROUS_APP_ACTIONS.has(act) || act.includes('delete') || act.includes('pay')) {
        return true;
      }
    } catch {
      // ignore
    }
    const lower = payload.toLowerCase();
    if (lower.includes('delete') || lower.includes("o'chir") || lower.includes('pay') || lower.includes("to'lov")) {
      return true;
    }
  }

  if (type === 'OPEN_APP') {
    const lowerSummary = step.inputSummary.toLowerCase();
    if (lowerSummary.includes('settings') || lowerSummary.includes('sozlama')) return true;
  }

  return false;
}

export function formatConfirmationPrompt(step: ToolStep): string {
  const type = (step.actionType ?? '').trim().toUpperCase();
  const tool = step.toolName.trim().toLowerCase();
  const payload = step.actionPayload ?? '';

  if (type === 'CALL' || tool === 'make_call') {
    return step.inputSummary ? `${step.inputSummary}'ga qo'ng'iroq qilinsinmi?` : "Qo'ng'iroq qilinsinmi?";
  }
  if (type === 'COMPOSE_EMAIL' || tool === 'compose_email') {
    const target = payload.split('|')[0]?.trim() || step.inputSummary;
    return target ? `${target}'ga email yuborilsinmi?` : 'Email yuborilsinmi?';
  }
  if (type === 'SHARE_TEXT' || tool === 'share_to_app') {
    return 'Matn ulashilsinmi?';
  }
  if (type === 'APP_ACTION') {
    try {
      const p = JSON.parse(payload);
      const appLabel = p.appLabel || step.inputSummary;
      const target = p.target || '';
      if (target) return `${appLabel}'da ${target}'ga amal bajarilsinmi?`;
      return `${appLabel} ichida amal bajarilsinmi?`;
    } catch {
      // fallback
    }
  }
  return `${step.inputSummary || step.toolName} — bajarilsinmi?`;
}

export function isExplicitApproval(utterance: string): boolean {
  const normalized = utterance
    .trim()
    .toLowerCase()
    .replace(/['`’]/g, '')
    .replace(/[.,!?;:"]/g, ' ')
    .replace(/\s+/g, ' ');
  if (!normalized) return false;
  const neg = new Set(['yoq', 'no', 'нет', 'bekor', 'toxta', 'stop', 'cancel', 'yuborma', 'rad']);
  const pos = new Set(['ha', 'yes', 'да', 'albatta', 'mayli', 'yubor', 'bajar', 'tasdiqla', 'ok', 'xop', 'send', 'confirm']);
  const tokens = normalized.split(' ');
  if (tokens.some((t) => neg.has(t)) || normalized.includes('kerak emas')) return false;
  return tokens.some((t) => pos.has(t));
}
