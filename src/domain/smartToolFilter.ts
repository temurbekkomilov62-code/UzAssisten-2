export interface NamedTool {
  name: string;
}

interface ToolRule {
  id: string;
  pattern: RegExp;
  tools: string[];
  priority: number;
}

const TOOL_RULES: ToolRule[] = [
  {
    id: 'math',
    pattern:
      /(?:\b\d+\s*[+\-*/^%]\s*\d+\b|\b(?:hisobla|foiz|ildiz|summa|nechchi|necha\s+bo['’‘]?l|calculate|percent|sqrt|посчита|вычисл|процент)|\b(?:sin|cos|tan|log)\s*\()/i,
    tools: ['calculate'],
    priority: 95,
  },
  {
    id: 'url',
    pattern: /(?:https?:\/\/|www\.|\b(?:sayt|havola|link|sahifa|url|website|webpage|fetch|scrape|скачай\s+страницу|ссылк))/i,
    tools: ['fetch_url', 'open_url'],
    priority: 92,
  },
  {
    id: 'github',
    pattern:
      /(?:\b(?:github|repo|repository|commit|branch|pull\s*request|git\b|репозитор|гитхаб)|(?:^|\s)[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+(?=\s|$))/i,
    tools: ['github_repos', 'github_read_file', 'smart_file_picker'],
    priority: 90,
  },
  {
    id: 'image_edit_or_gen',
    pattern:
      /(?:\b(?:rasm|surat|foto|photo|image|img|picture|draw|generat|chiz|rotate|aylantir|resize|qirq|crop|grayscale|sepia|invert|brightness|caption|yorug['’‘]|o['’‘]lcham|картинк|изображен|нарису|фото))/i,
    tools: ['generate_image', 'edit_device_image', 'inspect_image', 'open_device_file'],
    priority: 88,
  },
  {
    id: 'files',
    pattern:
      /(?:\b(?:fayl|papka|jild|skript|script|file|folder|read|edit|modify|replace|append|diff|tahrir|o['’‘]zgartir|saqla|o['’‘]qi|sarala|файл|папк|прочита|измен|созда)|\.(?:txt|json|csv|md|pdf|html|css|ts|tsx|js|jsx|py|kt|java|yml|yaml|xml|sql|sh)\b)/i,
    tools: [
      'smart_file_picker',
      'list_device_files',
      'read_device_file',
      'edit_device_file',
      'create_file',
      'open_device_file',
    ],
    priority: 86,
  },
  {
    id: 'telegram',
    pattern: /(?:\b(?:telegram|tg\b|bot|kanal|channel|chat\s*id|телеграм))/i,
    tools: ['telegram_updates', 'telegram_send', 'open_app', 'run_app_action'],
    priority: 90,
  },
  {
    id: 'instagram',
    pattern: /(?:\b(?:instagram|insta|ig\b|profil|reels|инстаграм))/i,
    tools: [
      'instagram_profile',
      'instagram_comments_list',
      'instagram_comment_add',
      'instagram_post_insights',
      'instagram_send_dm',
      'open_app',
      'run_app_action',
    ],
    priority: 90,
  },
  {
    id: 'gmail',
    pattern: /(?:\b(?:gmail|email|e-mail|pochta|xat\b|xatni|xatlar|inbox|elektron\s*pochta|письм|почт))/i,
    tools: ['gmail_list', 'gmail_read', 'gmail_send', 'gmail_reply', 'compose_email'],
    priority: 90,
  },
  {
    id: 'calendar',
    pattern:
      /(?:\b(?:calendar|kalendar|tadbir|uchrashuv|event|meeting|schedule|dushanba|seshanba|chorshanba|payshanba|juma|shanba|yakshanba|ertaga|bugun\s+soat|календар|встреч|событи))/i,
    tools: ['calendar_list_events', 'calendar_create_event', 'calendar_update_event', 'calendar_delete_event', 'schedule_reminder'],
    priority: 88,
  },
  {
    id: 'drive',
    pattern: /(?:\b(?:google\s*drive|drive|bulut|cloud|backup|zaxira|диск|драйв))/i,
    tools: ['google_drive_list', 'google_drive_read', 'google_drive_create', 'google_drive_delete', 'google_drive_rename'],
    priority: 88,
  },
  {
    id: 'docs',
    pattern: /(?:\b(?:google\s*docs|gdocs|docs\b|hujjat|документ))/i,
    tools: ['google_docs_read', 'google_docs_create', 'google_docs_append', 'create_file'],
    priority: 84,
  },
  {
    id: 'sheets',
    pattern: /(?:\b(?:google\s*sheets|sheet|excel|jadval|spreadsheet|таблиц))/i,
    tools: ['google_sheets_read', 'google_sheets_append', 'google_sheets_update'],
    priority: 88,
  },
  {
    id: 'notion',
    pattern: /(?:\b(?:notion|ноушн|заметк))/i,
    tools: ['notion_search'],
    priority: 90,
  },
  {
    id: 'slack',
    pattern: /(?:\b(?:slack|слак))/i,
    tools: ['slack_channels', 'slack_send_message'],
    priority: 90,
  },
  {
    id: 'spotify',
    pattern: /(?:\b(?:spotify|musiqa|qo['’‘]shiq|trek|pleylist|playlist|music|song|музык|спотифай))/i,
    tools: ['spotify_status', 'spotify_search', 'spotify_play', 'spotify_control', 'open_app'],
    priority: 88,
  },
  {
    id: 'tasks_trello',
    pattern: /(?:\b(?:vazifa|task|todoist|trello|kanban|doska|board|карточк|задач|доск))/i,
    tools: [
      'google_tasks_list',
      'google_tasks_create',
      'todoist_tasks_list',
      'todoist_task_create',
      'todoist_task_complete',
      'trello_boards_list',
      'trello_cards_list',
      'trello_card_create',
    ],
    priority: 86,
  },
  {
    id: 'cloud_storage_extra',
    pattern: /(?:\b(?:dropbox|onedrive|one\s*drive|microsoft|whatsapp|вацап|вотсап|дропбокс|вандрайв))/i,
    tools: ['dropbox_list', 'dropbox_upload', 'onedrive_list', 'onedrive_upload', 'whatsapp_send_message'],
    priority: 88,
  },
  {
    id: 'youtube',
    pattern: /(?:\b(?:youtube|yutub|youtube\s+video|ютуб|видео))/i,
    tools: ['youtube_search', 'open_app', 'run_app_action'],
    priority: 84,
  },
  {
    id: 'weather',
    pattern: /(?:\b(?:ob[\s-]?havo|havo|harorat|weather|погод|температур))/i,
    tools: ['get_weather'],
    priority: 88,
  },
  {
    id: 'currency',
    pattern: /(?:\b(?:valyuta|kurs|dollar|rubl|yevro|euro|валют|курс|доллар|рубл))/i,
    tools: ['get_currency_rate'],
    priority: 88,
  },
  {
    id: 'translate',
    pattern: /(?:\b(?:tarjima|translate|перевод|переведи|translate))/i,
    tools: ['translate_text'],
    priority: 88,
  },
  {
    id: 'document',
    pattern: /(?:\b(?:pdf|hujjat|document|документ|maqola|article|skan))|https?:\/\/\S+\.pdf/i,
    tools: ['read_document', 'fetch_url'],
    priority: 84,
  },
  {
    id: 'webhook',
    pattern: /(?:\b(?:webhook|connector|ulagich|api\s*call|endpoint|вебхук|коннектор))/i,
    tools: ['custom_connector_call'],
    priority: 86,
  },
  {
    id: 'apps',
    pattern:
      /(?:\b(?:ilova|open\s+app|youtube|whatsapp|maps|xarita|chrome|qo['’‘]ng['’‘]iroq|sms\b|navigat|открой|приложен|звон|карт))/i,
    tools: ['connected_apps', 'open_app', 'run_app_action', 'open_url'],
    priority: 76,
  },
  {
    id: 'reminder_routine',
    pattern:
      /(?:\b(?:eslat|budilnik|timer|taymer|soat\s+\d|daqiqa|minutdan|har\s+kuni|routine|rutina|remind|alarm|cancel\s+routine|напомн|будильник|таймер|рутин))/i,
    tools: ['schedule_reminder', 'schedule_routine', 'list_routines', 'cancel_routine'],
    priority: 84,
  },
  {
    id: 'time_device',
    pattern:
      /(?:\b(?:soat\s*necha|vaqt\b|bugungi\s+sana|batareya|battery|qurilma\s+holat|device\s+status|what\s+time|время|батаре))/i,
    tools: ['get_time', 'device_status'],
    priority: 80,
  },
  {
    id: 'memory_profile',
    pattern:
      /(?:\b(?:eslab\s*qol|esda\s*saqla|xotira|remember|memory|ismim|haqimda|oxirgi\s+amal|recent\s+action|запомн|памят|профил))/i,
    tools: ['remember_fact', 'user_profile', 'recent_actions'],
    priority: 82,
  },
];

// Avoid triggering file tool purely for common non-file uses of "yoz"/"create"/"read"
const ACTION_VERB_GUARD_ONLY = /\b(?:yoz|write|create|och|read|top)\b/i;

export function matchToolCategories(query: string): string[] {
  const q = query.trim();
  if (!q) return [];
  const matched: string[] = [];
  for (const rule of TOOL_RULES) {
    if (rule.pattern.test(q)) {
      if (
        rule.id === 'files' &&
        ACTION_VERB_GUARD_ONLY.test(q) &&
        !/(?:fayl|papka|jild|kod|skript|script|txt|json|csv|md|pdf|html|css|ts|tsx|js|py|file|folder|edit|diff|tahrir|saqla|файл|папк)/i.test(
          q,
        )
      ) {
        continue;
      }
      matched.push(rule.id);
    }
  }
  return matched;
}

/**
 * Selects only the most relevant tools for a user prompt to save tokens.
 * Returns [] when the prompt looks like pure Q&A requiring no tool call.
 */
export function selectRelevantTools<T extends NamedTool>(
  allTools: T[],
  query: string,
  maxTools = 8,
): T[] {
  const q = query.trim();
  if (!q || allTools.length === 0) return [];

  const toolMap = new Map(allTools.map((t) => [t.name, t]));
  const scoreMap = new Map<string, number>();

  for (const rule of TOOL_RULES) {
    if (!rule.pattern.test(q)) continue;
    if (
      rule.id === 'files' &&
      ACTION_VERB_GUARD_ONLY.test(q) &&
      !/(?:fayl|papka|jild|kod|skript|script|txt|json|csv|md|pdf|html|css|ts|tsx|js|py|file|folder|edit|diff|tahrir|saqla|файл|папк)/i.test(
        q,
      )
    ) {
      continue;
    }
    rule.tools.forEach((toolName, idx) => {
      if (!toolMap.has(toolName)) return;
      const bonus = Math.max(0, 10 - idx);
      const nextScore = (scoreMap.get(toolName) || 0) + rule.priority + bonus;
      scoreMap.set(toolName, nextScore);
    });
  }

  // Also boost any tool whose exact name or main keyword appears directly in query
  const lowerQ = q.toLowerCase();
  for (const tool of allTools) {
    const cleanName = tool.name.toLowerCase();
    if (lowerQ.includes(cleanName)) {
      scoreMap.set(tool.name, (scoreMap.get(tool.name) || 0) + 120);
    }
  }

  if (scoreMap.size === 0) {
    return [];
  }

  return Array.from(scoreMap.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, maxTools)
    .map(([name]) => toolMap.get(name)!)
    .filter(Boolean);
}
