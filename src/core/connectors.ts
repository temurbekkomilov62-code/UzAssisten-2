export type ConnectorCategory =
  | 'ALL'
  | 'WORKSPACE'
  | 'COMMUNICATION'
  | 'PRODUCTIVITY'
  | 'DEVELOPER'
  | 'DEVICE'
  | 'MCP';

export interface ConnectorCategoryMeta {
  id: ConnectorCategory;
  labelUz: string;
}

export const CONNECTOR_CATEGORIES: ConnectorCategoryMeta[] = [
  { id: 'ALL', labelUz: 'Barchasi' },
  { id: 'WORKSPACE', labelUz: 'Google' },
  { id: 'COMMUNICATION', labelUz: 'Aloqa' },
  { id: 'PRODUCTIVITY', labelUz: 'Mahsuldorlik' },
  { id: 'DEVELOPER', labelUz: 'Dasturlash' },
  { id: 'DEVICE', labelUz: 'Qurilma' },
  { id: 'MCP', labelUz: 'MCP' },
];

export type ConnectorAuthType = 'OAuth' | 'API kalit' | 'MCP URL' | 'Android ruxsat' | 'Ichki';

export interface ConnectorDescriptor {
  id: string;
  name: string;
  subtitleUz: string;
  category: Exclude<ConnectorCategory, 'ALL'>;
  authType: ConnectorAuthType;
  capabilities: string[];
  builtIn?: boolean;
  defaultEnabled?: boolean;
  docsHintUz?: string;
}

export interface McpServerConfig {
  id: string;
  name: string;
  endpointUrl: string;
  authToken?: string;
  enabled: boolean;
}

export interface CustomWebhookConfig {
  id: string;
  name: string;
  url: string;
  method: 'POST' | 'GET';
  description: string;
}

export const CONNECTOR_CATALOG: ConnectorDescriptor[] = [
  {
    id: 'google_drive',
    name: 'Google Drive',
    subtitleUz: "Fayl qidirish, hujjat o'qish va kontekstga biriktirish",
    category: 'WORKSPACE',
    authType: 'OAuth',
    capabilities: ['Qidiruv', "O'qish", 'Tahlil'],
    docsHintUz: 'Google hisobingiz bilan ulang',
  },
  {
    id: 'gmail',
    name: 'Gmail',
    subtitleUz: 'Xatlarni qisqartirish, qidirish va javob qoralama tayyorlash',
    category: 'WORKSPACE',
    authType: 'OAuth',
    capabilities: ['Xatlar', 'Qoralama', 'Qidiruv'],
    docsHintUz: 'Tasdiqsiz xat yuborilmaydi',
  },
  {
    id: 'google_calendar',
    name: 'Google Calendar',
    subtitleUz: 'Kun tartibi, uchrashuvlar va eslatmalar boshqaruvi',
    category: 'WORKSPACE',
    authType: 'OAuth',
    capabilities: ['Taqvim', 'Reja', 'Eslatma'],
    docsHintUz: 'Kunlik brifing bilan ishlaydi',
  },
  {
    id: 'telegram',
    name: 'Telegram Bot',
    subtitleUz: 'Chat va kanal bilan sinxronlash, tezkor buyruqlar',
    category: 'COMMUNICATION',
    authType: 'API kalit',
    capabilities: ['Xabarlar', 'Mini App', 'Bildirishnoma'],
    defaultEnabled: true,
    docsHintUz: 'BotFather token orqali ulanadi',
  },
  {
    id: 'slack',
    name: 'Slack',
    subtitleUz: 'Jamoa kanallari va muhim xabarlarni kuzatish',
    category: 'COMMUNICATION',
    authType: 'OAuth',
    capabilities: ['Kanallar', 'Qisqartma'],
  },
  {
    id: 'notion',
    name: 'Notion',
    subtitleUz: "Bilimlar bazasi, sahifalar va vazifalar ro'yxati",
    category: 'PRODUCTIVITY',
    authType: 'OAuth',
    capabilities: ['Sahifalar', 'Qidiruv', 'Vazifalar'],
  },
  {
    id: 'spotify',
    name: 'Spotify',
    subtitleUz: 'Musiqa boshqaruvi va pleylist tavsiyalari',
    category: 'PRODUCTIVITY',
    authType: 'OAuth',
    capabilities: ['Ijro', 'Qidiruv'],
  },
  {
    id: 'github',
    name: 'GitHub',
    subtitleUz: "Repozitoriy o'qish, issue ochish va diff tahlili",
    category: 'DEVELOPER',
    authType: 'API kalit',
    capabilities: ['Repo', 'Fayllar', 'Issues'],
    defaultEnabled: true,
    docsHintUz: 'FreeBuff jamoasi bilan bevosita ishlaydi',
  },
  {
    id: 'webhooks',
    name: 'Custom Webhooks',
    subtitleUz: 'Tashqi API va avtomatlashtirish oqimlariga ulanish',
    category: 'DEVELOPER',
    authType: 'API kalit',
    capabilities: ['HTTP', 'Avtomatika'],
  },
  {
    id: 'ultron_accessibility',
    name: 'Ultron & Skydive Ekran',
    subtitleUz: "Ekran o'qish, vizual strelka, OTP himoyasi va xavfsiz bosish",
    category: 'DEVICE',
    authType: 'Android ruxsat',
    capabilities: ['Annotatsiya', 'Takeover', 'Shield'],
    builtIn: true,
    defaultEnabled: true,
    docsHintUz: 'Maxsus imkoniyatlar ruxsatini yoqing',
  },
  {
    id: 'shizuku_shell',
    name: 'Shizuku Shell',
    subtitleUz: "Xavfsiz tekshiruvdan o'tgan ADB/shell buyruqlar",
    category: 'DEVICE',
    authType: 'Android ruxsat',
    capabilities: ['Shell', 'Guardrails'],
    builtIn: true,
  },
  {
    id: 'voice_live',
    name: 'Jonli Ovoz (Skydive)',
    subtitleUz: 'Real-time WebSocket ovozli suhbat va tezkor refleks',
    category: 'DEVICE',
    authType: 'Ichki',
    capabilities: ['Voice', 'Barge-in', 'Refleks'],
    builtIn: true,
    defaultEnabled: true,
  },
];

export function filterConnectors(
  category: ConnectorCategory = 'ALL',
  query = '',
  items: ConnectorDescriptor[] = CONNECTOR_CATALOG,
): ConnectorDescriptor[] {
  const needle = query.trim().toLowerCase();
  return items.filter((item) => {
    const catOk = category === 'ALL' || item.category === category;
    const qOk =
      needle === '' ||
      item.name.toLowerCase().includes(needle) ||
      item.subtitleUz.toLowerCase().includes(needle) ||
      item.capabilities.some((c) => c.toLowerCase().includes(needle));
    return catOk && qOk;
  });
}

export function validateMcpServerInput(
  name: string,
  endpointUrl: string,
  existingCount = 0,
  bearerToken = '',
): { ok: true; server: McpServerConfig } | { ok: false; error: string } {
  const cleanName = name.trim();
  const cleanUrl = endpointUrl.trim();
  if (!cleanName) {
    return { ok: false, error: "Server nomi bo'sh bo'lishi mumkin emas." };
  }
  const lower = cleanUrl.toLowerCase();
  const validScheme =
    lower.startsWith('https://') ||
    lower.startsWith('http://127.0.0.1') ||
    lower.startsWith('http://localhost');
  if (!validScheme) {
    return {
      ok: false,
      error: "MCP URL manzili https:// (yoki localhost) bilan boshlanishi shart.",
    };
  }
  const slug = cleanName.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_|_$/g, '') || 'server';
  return {
    ok: true,
    server: {
      id: `mcp_${slug}_${existingCount + 1}`,
      name: cleanName,
      endpointUrl: cleanUrl,
      authToken: bearerToken.trim() || undefined,
      enabled: true,
    },
  };
}
