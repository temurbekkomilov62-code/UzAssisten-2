import pathlib, re
root = pathlib.Path('core/src/main/res')
data = {
 'values': {
  'agents_screen_title': 'Agentlar xonasi',
  'agents_screen_subtitle': "Ilova ichidagi yordamchi agentlar",
  'agent_screen_title': 'Ekran agenti',
  'agent_screen_desc': "Ekranni o'qish va boshqarish",
  'agent_voice_title': 'Ovoz agenti',
  'agent_voice_desc': "Jonli ovozli suhbat va buyruqlar",
  'agent_apps_title': 'Ulangan ilovalar',
  'agent_apps_desc': 'Ilovalarda amallar bajarish',
  'agent_open_settings': 'Sozlamalar',
  'agent_open': 'Ochish',
 },
 'values-en': {
  'agents_screen_title': 'Agents room',
  'agents_screen_subtitle': 'Helper agents in the app',
  'agent_screen_title': 'Screen agent',
  'agent_screen_desc': 'Read and control the screen',
  'agent_voice_title': 'Voice agent',
  'agent_voice_desc': 'Live voice chat and commands',
  'agent_apps_title': 'Connected apps',
  'agent_apps_desc': 'Perform actions in apps',
  'agent_open_settings': 'Settings',
  'agent_open': 'Open',
 },
 'values-ru': {
  'agents_screen_title': 'Комната агентов',
  'agents_screen_subtitle': 'Вспомогательные агенты',
  'agent_screen_title': 'Экранный агент',
  'agent_screen_desc': 'Чтение и управление экраном',
  'agent_voice_title': 'Голосовой агент',
  'agent_voice_desc': 'Живой голосовой чат и команды',
  'agent_apps_title': 'Подключённые приложения',
  'agent_apps_desc': 'Действия в приложениях',
  'agent_open_settings': 'Настройки',
  'agent_open': 'Открыть',
 },
}
for d, vals in data.items():
    p = root / d / 'strings.xml'
    t = p.read_text(encoding='utf-8')
    existing = set(re.findall(r'<string name="(\w+)">', t))
    lines = ''
    for k, v in vals.items():
        if k in existing: continue
        v = v.replace("'", "\\'")
        lines += f'    <string name="{k}">{v}</string>\n'
    if lines:
        p.write_text(t.replace('</resources>', lines + '</resources>'), encoding='utf-8')
print('ok')
EOF