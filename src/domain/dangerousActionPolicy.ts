import type { ToolStep } from '../types/models';

export const DangerousActionPolicy = {
  CONFIRM_PROMPT_UZ: 'Yuboraymi, janob?',
  CALL_CONFIRM_PROMPT_UZ: "Qo'ng'iroq qilaymi, janob?",
  CONFIRMATION_TIMEOUT_SECONDS: 60,

  DANGEROUS_ACTION_TYPES: new Set(['SEND_SMS', 'MAKE_CALL', 'COMPOSE_EMAIL', 'SHARE_TEXT']),

  DANGEROUS_APP_ACTIONS: new Set(['message', 'sms', 'call', 'email', 'share']),

  isDangerous(step: ToolStep): boolean {
    if (!step.actionType) return false;
    if (DangerousActionPolicy.DANGEROUS_ACTION_TYPES.has(step.actionType)) return true;
    if (step.actionType === 'APP_ACTION' && step.actionPayload) {
      try {
        const parsed = JSON.parse(step.actionPayload);
        const action = String(parsed.action || '').toLowerCase();
        return DangerousActionPolicy.DANGEROUS_APP_ACTIONS.has(action);
      } catch {
        return false;
      }
    }
    return false;
  },

  confirmQuestion(step: ToolStep): string {
    if (step.actionType === 'MAKE_CALL') return DangerousActionPolicy.CALL_CONFIRM_PROMPT_UZ;
    if (step.actionType === 'APP_ACTION' && step.actionPayload) {
      try {
        const parsed = JSON.parse(step.actionPayload);
        if (String(parsed.action || '').toLowerCase() === 'call') {
          return DangerousActionPolicy.CALL_CONFIRM_PROMPT_UZ;
        }
      } catch {
        // fallback
      }
    }
    return DangerousActionPolicy.CONFIRM_PROMPT_UZ;
  },
};
