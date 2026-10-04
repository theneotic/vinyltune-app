import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.theneotic.vinylogue',
  appName: 'Vinylogue',
  webDir: 'www',
  server: {
    androidScheme: 'https',
    allowNavigation: ['vinylogue.vercel.app', 'music.youtube.com', 'www.youtube.com']
  }
};

export default config;
