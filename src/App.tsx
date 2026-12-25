import React, { useEffect, useState } from 'react';
import { AppShell } from './components/AppShell';
import { AppProvider, useApp } from './context/AppContext';
import { AgentsScreen } from './screens/AgentsScreen';
import { ChatScreen } from './screens/ChatScreen';
import { ConnectedAppsScreen } from './screens/ConnectedAppsScreen';
import { ConnectorsScreen } from './screens/ConnectorsScreen';
import { DeviceFilesScreen } from './screens/DeviceFilesScreen';
import { DiscoverScreen } from './screens/DiscoverScreen';
import { HomeScreen } from './screens/HomeScreen';
import { LibraryScreen } from './screens/LibraryScreen';
import { RemindersScreen } from './screens/RemindersScreen';
import { SettingsScreen } from './screens/SettingsScreen';
import { SpacesScreen } from './screens/SpacesScreen';
import { VoiceCallScreen } from './screens/VoiceCallScreen';
import { initTelegramMiniApp, syncTelegramBackButton } from './services/telegramMiniApp';

const MainRouter: React.FC = () => {
  const { route, goBack } = useApp();
  const [drawerOpen, setDrawerOpen] = useState(false);

  useEffect(() => {
    initTelegramMiniApp();
  }, []);

  useEffect(() => {
    return syncTelegramBackButton(route !== 'home' || drawerOpen, () => {
      if (drawerOpen) {
        setDrawerOpen(false);
        return;
      }
      goBack();
    });
  }, [route, drawerOpen, goBack]);

  const openMenu = () => setDrawerOpen(true);

  return (
    <AppShell drawerOpen={drawerOpen} onCloseDrawer={() => setDrawerOpen(false)}>
      {route === 'home' && <HomeScreen onOpenMenu={openMenu} />}
      {route === 'discover' && <DiscoverScreen onOpenMenu={openMenu} />}
      {route === 'library' && <LibraryScreen onOpenMenu={openMenu} />}
      {route === 'spaces' && <SpacesScreen onOpenMenu={openMenu} />}
      {route === 'agents' && <AgentsScreen onOpenMenu={openMenu} />}
      {route === 'chat' && <ChatScreen />}
      {route === 'voice_call' && <VoiceCallScreen />}
      {route === 'settings' && <SettingsScreen />}
      {route === 'connected_apps' && <ConnectedAppsScreen />}
      {route === 'reminders' && <RemindersScreen />}
      {route === 'device_files' && <DeviceFilesScreen onOpenMenu={openMenu} />}
      {route === 'connectors' && <ConnectorsScreen />}
    </AppShell>
  );
};

export function App() {
  return (
    <AppProvider>
      <MainRouter />
    </AppProvider>
  );
}

export default App;
