import { Redirect } from 'expo-router';

import AppTabs from '@/components/app-tabs';
import LoadingScreen from '@/components/LoadingScreen';
import { useAuth } from '@/context/AuthContext';

export default function TabLayout() {
  const { token, isLoading } = useAuth();

  // Still checking AsyncStorage for a saved token - avoid flashing the
  // login screen before we actually know whether the user is signed in.
  if (isLoading) {
    return <LoadingScreen />;
  }

  if (!token) {
    return <Redirect href="/login" />;
  }

  return <AppTabs />;
}
