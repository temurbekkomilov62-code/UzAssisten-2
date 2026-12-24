import type { ToolStep } from '../types/models';

export const DangerousActionPolicy = {
  CONFIRM_PROMPT_UZ: 'Yuboraymi, janob?',
  CALL_CONFIRM_PROMPT_UZ: "Qo'ng'iroq qilaymi, janob?",
  CONFIRMATION_TIMEOUT_SECONDS: 60,

  DANGEROUS_ACTION_TYPES: new Set([
    'SEND_SMS',
    'MAKE_CALL',
    'COMPOSE_EMAIL',
    'SHARE_TEXT',
    'GMAIL_SEND',
    'CALENDAR_CREATE',
    'DRIVE_CREATE',
    'DOCS_CREATE',
    'SHEETS_APPEND',
    'SLACK_SEND',
    'TELEGRAM_SEND',
    'WEBHOOK_CALL',
  ]),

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
    if (step.actionType === 'GMAIL_SEND') return 'Gmail orqali xatni yuboraymi, janob?';
    if (step.actionType === 'CALENDAR_CREATE') return 'Google Calendar’ga yangi tadbir qo‘shaymi?';
    if (step.actionType === 'DRIVE_CREATE') return 'Google Drive’ga fayl saqlaymi?';
    if (step.actionType === 'DOCS_CREATE') return 'Yangi Google Docs hujjatini yarataymi?';
    if (step.actionType === 'SHEETS_APPEND') return 'Google Sheets jadvaliga qator qo‘shaymi?';
    if (step.actionType === 'SLACK_SEND') return 'Slack kanaliga xabarni yuboraymi?';
    if (step.actionType === 'TELEGRAM_SEND') return 'Telegram orqali xabarni yuboraymi?';
    if (step.actionType === 'WEBHOOK_CALL') return 'Tashqi Webhook ulagichiga so‘rov yuboraymi?';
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
