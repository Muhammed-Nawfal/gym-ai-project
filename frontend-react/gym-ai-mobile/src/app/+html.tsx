import { ScrollViewStyleReset } from "expo-router/html";
import type { PropsWithChildren } from "react";

// Root HTML for the static web export (`npx expo export -p web`). This file only runs at
// build time in Node - it never ships to the browser or the native apps - so keep it free
// of browser APIs and app code.
//
// It adds what makes the site installable ("Add to Home Screen") and link-preview friendly:
// the web app manifest, iOS home-screen meta tags, theme colour, a page title and Open Graph tags.

const TITLE = "JackZilla - Your AI gym coach";
const DESCRIPTION =
  "Track workouts and personal records, and get training plans that fit you from Jack, your AI gym coach.";

// Optional: the public URL of the deployed site (no trailing slash), set when running the
// export, e.g. EXPO_PUBLIC_SITE_URL=https://jackzilla.example.com npx expo export -p web
// Link previews (LinkedIn, Slack, iMessage) need an absolute image URL, so without it the
// og:image tags are skipped rather than emitted wrong.
const SITE_URL = (process.env.EXPO_PUBLIC_SITE_URL ?? "").replace(/\/+$/, "");

export default function Root({ children }: PropsWithChildren) {
  return (
    <html lang="en">
      <head>
        <meta charSet="utf-8" />
        <meta httpEquiv="X-UA-Compatible" content="IE=edge" />
        {/* viewport-fit=cover lets the app draw under the iPhone notch when installed. */}
        <meta
          name="viewport"
          content="width=device-width, initial-scale=1, shrink-to-fit=no, viewport-fit=cover"
        />

        {/* The <title> itself is set in _layout.tsx via expo-router/head (see the note there). */}
        <meta name="description" content={DESCRIPTION} />

        {/* Installable web app */}
        <link rel="manifest" href="/manifest.json" />
        <meta name="theme-color" content="#000000" />
        <link rel="icon" href="/favicon.ico" sizes="any" />
        <link rel="icon" type="image/png" sizes="192x192" href="/icon-192.png" />
        <link rel="apple-touch-icon" href="/apple-touch-icon.png" />
        <meta name="mobile-web-app-capable" content="yes" />
        <meta name="apple-mobile-web-app-capable" content="yes" />
        <meta name="apple-mobile-web-app-title" content="JackZilla" />
        <meta name="apple-mobile-web-app-status-bar-style" content="black-translucent" />

        {/* Link previews */}
        <meta property="og:type" content="website" />
        <meta property="og:site_name" content="JackZilla" />
        <meta property="og:title" content={TITLE} />
        <meta property="og:description" content={DESCRIPTION} />
        <meta name="twitter:card" content="summary_large_image" />
        {SITE_URL ? (
          <>
            <meta property="og:url" content={SITE_URL} />
            <meta property="og:image" content={`${SITE_URL}/og-image.png`} />
            <meta property="og:image:width" content="1200" />
            <meta property="og:image:height" content="630" />
            <meta name="twitter:image" content={`${SITE_URL}/og-image.png`} />
          </>
        ) : null}

        {/* Same reset Expo's default document uses (full-height #root, no body scroll) */}
        <ScrollViewStyleReset />
        {/* Black behind the app so there is no white flash while the bundle loads. */}
        <style dangerouslySetInnerHTML={{ __html: "html,body{background-color:#000}" }} />
      </head>
      <body>{children}</body>
    </html>
  );
}
