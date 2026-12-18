import { Platform } from "react-native";

/**
 * Builds the multipart body for POST /api/users/me/profile-picture.
 *
 * Native (iOS/Android): React Native's FormData takes a { uri, name, type } descriptor.
 * Web: that descriptor would be sent as the text "[object Object]", so we fetch the picked
 * image and attach it as a real Blob. (The server decides the real type from the file's bytes.)
 */
export async function buildProfilePictureForm(uri: string): Promise<FormData> {
  const form = new FormData();

  if (Platform.OS === "web") {
    const blob = await (await fetch(uri)).blob();
    form.append("file", blob, "profile-picture");
  } else {
    form.append("file", {
      uri,
      name: "profile-picture.jpg",
      type: "image/jpeg",
    } as any);
  }

  return form;
}
