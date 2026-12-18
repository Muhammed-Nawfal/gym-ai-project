import { DarkTheme, DefaultTheme, Stack, ThemeProvider } from 'expo-router';
import Head from 'expo-router/head';
import * as SplashScreen from 'expo-splash-screen';
import { useEffect } from 'react';
import { Platform, StyleSheet, View, useColorScheme } from 'react-native';

import { wakeBackend } from '@/api/client';
import { AnimatedSplashOverlay } from '@/components/animated-icon';
import { AuthProvider } from '@/context/AuthContext';

import '../../global.css';

SplashScreen.preventAutoHideAsync();

export default function RootLayout() {
  const colorScheme = useColorScheme();
  useEffect(() => {
    wakeBackend();
  }, []);
  return (
    <ThemeProvider value={colorScheme === 'dark' ? DarkTheme : DefaultTheme}>
      <AuthProvider>
        {/* Browser tab title. It has to come from here rather than +html.tsx: Expo Router's
            static export always emits its own (empty) <title> first, and browsers use the first one. */}
        {Platform.OS === 'web' ? (
          <Head>
            <title>JackZilla - Your AI gym coach</title>
          </Head>
        ) : null}
        <AnimatedSplashOverlay />
        {/* On a wide browser window, keep the app a phone-width column instead of stretching it edge to edge. */}
        <View style={styles.page}>
          <View style={styles.frame}>
            <Stack screenOptions={{ headerShown: false }} />
          </View>
        </View>
      </AuthProvider>
    </ThemeProvider>
  );
}

const styles = StyleSheet.create({
  page: {
    flex: 1,
    backgroundColor: '#000',
    alignItems: 'center',
  },
  frame: {
    flex: 1,
    width: '100%',
    maxWidth: Platform.OS === 'web' ? 560 : undefined,
    // Subtle edges so the column reads as the app on a wide screen (invisible on phones).
    ...(Platform.OS === 'web' ? { borderLeftWidth: 1, borderRightWidth: 1, borderColor: 'rgba(212, 175, 55, 0.12)' } : {}),
  },
});
