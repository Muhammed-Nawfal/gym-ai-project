import * as ImagePicker from "expo-image-picker";
import { useRouter } from "expo-router";
import { Calendar, Edit2, LogOut, Save, User as UserIcon, X } from "lucide-react-native";
import React, { useEffect, useState } from "react";
import { Image, ScrollView, StyleSheet, Text, TouchableOpacity, View } from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";
import client, { resolveMediaUrl } from "../../api/client";
import DropDownTextField from "../../components/DropDownTextField";
import TextField from "../../components/TextField";
import { useAuth } from "../../context/AuthContext";
import LoadingScreen from "../../components/LoadingScreen";
import { Goal } from "../../types/Goal";
import { SkillLevel } from "../../types/SkillLevel";
import { appColors, goldAlpha } from "../../constants/appColors";
import { buildProfilePictureForm } from "../../utils/uploads";

export default function Profile() {
  const router = useRouter();
  const { token, logout } = useAuth();

  const [user, setUser] = useState<any>(null);
  const [formData, setFormData] = useState<any>(null);
  const [isEditing, setIsEditing] = useState(false);
  const [imageUri, setImageUri] = useState<string | null>(null);
  // Uploaded pictures live on the server's disk. On hosts with an ephemeral filesystem (e.g. Render's
  // free tier) they vanish on restart, so a stored URL can 404 - fall back to initials instead of a blank circle.
  const [brokenAvatarUrl, setBrokenAvatarUrl] = useState<string | null>(null);

  const fetchProfile = () => {
    client
      .get("/api/users/me", { headers: { Authorization: `Bearer ${token}` } })
      .then((res) => {
        setUser(res.data);
        setFormData(res.data);
      })
      .catch((err) => console.error("Failed to fetch profile:", err));
  };

  useEffect(() => {
    fetchProfile();
  }, []);

  const handleChange = (field: string, value: string) => {
    setFormData((prev: any) => ({ ...prev, [field]: value }));
  };

  const handleSave = async () => {
    try {
      const res = await client.put("/api/users/me", formData, {
        headers: { Authorization: `Bearer ${token}` },
      });
      setUser(res.data);
      setFormData(res.data);
      setIsEditing(false);
    } catch (err) {
      console.error("Failed to update profile:", err);
    }
  };

  const handleCancel = () => {
    setFormData(user);
    setIsEditing(false);
  };

  const handlePickImage = async () => {
    const permission = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!permission.granted) return;

    const result = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ["images"],
      quality: 0.8,
    });

    if (!result.canceled && result.assets.length > 0) {
      setImageUri(result.assets[0].uri);
    }
  };

  const handleUploadImage = async () => {
    if (!imageUri) return;

    try {
      const uploadData = await buildProfilePictureForm(imageUri);
      await client.post("/api/users/me/profile-picture", uploadData, {
        headers: {
          "Content-Type": "multipart/form-data",
          Authorization: `Bearer ${token}`,
        },
      });
      setImageUri(null);
      setBrokenAvatarUrl(null);
      fetchProfile();
    } catch (err) {
      console.error("Failed to upload profile picture:", err);
    }
  };

  const handleLogout = () => {
    logout();
    router.replace("/login");
  };

  if (!user) {
    return <LoadingScreen />;
  }

  const goalOptions = [
    { value: Goal.CUTTING, label: "Cutting (Fat Loss)" },
    { value: Goal.BULKING, label: "Bulking (Muscle Gain)" },
    { value: Goal.BODY_RECOMPOSITION, label: "Body Recomposition" },
  ];

  const skillLevelOptions = [
    { value: SkillLevel.BEGINNER, label: "Beginner" },
    { value: SkillLevel.INTERMEDIATE_LIFTER, label: "Intermediate Lifter" },
    { value: SkillLevel.ADVANCED_LIFTER, label: "Advanced Lifter" },
  ];

  return (
    <SafeAreaView style={styles.screen} edges={["top", "left", "right"]}>
      <ScrollView contentContainerStyle={styles.content}>
      <View style={styles.headerRow}>
        <View>
          <Text style={styles.h1}>Your Profile</Text>
          <Text style={styles.muted}>Manage your personal info and fitness goals</Text>
        </View>
        <TouchableOpacity style={styles.logoutButton} onPress={handleLogout}>
          <LogOut color={appColors.muted} size={16} />
          <Text style={styles.logoutText}>Logout</Text>
        </TouchableOpacity>
      </View>

      <View style={styles.avatarCard}>
        <TouchableOpacity style={styles.avatarWrap} onPress={handlePickImage}>
          {imageUri ? (
            <Image source={{ uri: imageUri }} style={styles.avatarImage} />
          ) : user.profilePictureUrl && user.profilePictureUrl !== brokenAvatarUrl ? (
            <Image
              source={{ uri: resolveMediaUrl(user.profilePictureUrl) }}
              style={styles.avatarImage}
              onError={() => setBrokenAvatarUrl(user.profilePictureUrl)}
            />
          ) : (
            <View style={styles.avatarInitials}>
              <Text style={styles.avatarInitialsText}>
                {user.firstName?.charAt(0)}
                {user.lastName?.charAt(0)}
              </Text>
            </View>
          )}
        </TouchableOpacity>

        {imageUri && (
          <TouchableOpacity style={styles.uploadButton} onPress={handleUploadImage}>
            <Text style={styles.uploadButtonText}>Upload Photo</Text>
          </TouchableOpacity>
        )}

        <Text style={styles.name}>
          {user.firstName} {user.lastName}
        </Text>
        <Text style={styles.muted}>{user.userName}</Text>

        <View style={styles.skillBadge}>
          <Text style={styles.skillBadgeText}>{user.skillLevel}</Text>
        </View>

        <View style={styles.joinedRow}>
          <Calendar color={appColors.muted} size={14} />
          <Text style={styles.muted}>
            Joined {user.createdAt ? new Date(user.createdAt).toLocaleDateString() : "N/A"}
          </Text>
        </View>
      </View>

      <View style={styles.infoCard}>
        <View style={styles.infoHeaderRow}>
          <View style={styles.infoHeaderTitle}>
            <UserIcon color={appColors.gold} size={16} />
            <Text style={styles.infoHeaderText}>Personal Information</Text>
          </View>

          {!isEditing ? (
            <TouchableOpacity style={styles.editButton} onPress={() => setIsEditing(true)}>
              <Edit2 color={appColors.black} size={13} />
              <Text style={styles.editButtonText}>Edit</Text>
            </TouchableOpacity>
          ) : (
            <View style={{ flexDirection: "row", gap: 8 }}>
              <TouchableOpacity style={styles.editButton} onPress={handleSave}>
                <Save color={appColors.black} size={13} />
                <Text style={styles.editButtonText}>Save</Text>
              </TouchableOpacity>
              <TouchableOpacity style={styles.cancelButton} onPress={handleCancel}>
                <X color={appColors.danger} size={13} />
                <Text style={styles.cancelButtonText}>Cancel</Text>
              </TouchableOpacity>
            </View>
          )}
        </View>

        <View style={{ gap: 12 }}>
          <TextField
            label="First Name"
            value={formData.firstName ?? ""}
            editable={isEditing}
            onChange={(v) => handleChange("firstName", v)}
          />
          <TextField
            label="Last Name"
            value={formData.lastName ?? ""}
            editable={isEditing}
            onChange={(v) => handleChange("lastName", v)}
          />
          <TextField
            label="Username"
            value={formData.userName ?? ""}
            editable={isEditing}
            onChange={(v) => handleChange("userName", v)}
          />
          <TextField
            label="Email"
            value={formData.email ?? ""}
            editable={isEditing}
            type="email"
            onChange={(v) => handleChange("email", v)}
          />
          <TextField
            label="Date of Birth"
            value={formData.dob ?? ""}
            editable={isEditing}
            onChange={(v) => handleChange("dob", v)}
          />
          <TextField
            label="Height (cm)"
            value={String(formData.height ?? "")}
            editable={isEditing}
            type="number"
            onChange={(v) => handleChange("height", v)}
          />
          <TextField
            label="Current Weight (kg)"
            value={String(formData.weight ?? "")}
            editable={isEditing}
            type="number"
            onChange={(v) => handleChange("weight", v)}
          />
          <TextField
            label="Goal Weight (kg)"
            value={String(formData.goalWeight ?? "")}
            editable={isEditing}
            type="number"
            onChange={(v) => handleChange("goalWeight", v)}
          />
          <DropDownTextField
            label="Fitness Goal"
            value={formData.userGoal ?? ""}
            onChange={(v) => handleChange("userGoal", v)}
            editable={isEditing}
            options={goalOptions}
          />
          <DropDownTextField
            label="Skill Level"
            value={formData.skillLevel ?? ""}
            onChange={(v) => handleChange("skillLevel", v)}
            editable={isEditing}
            options={skillLevelOptions}
          />
        </View>
      </View>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    backgroundColor: appColors.black,
  },
  content: {
    padding: 20,
    gap: 16,
  },
  headerRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "flex-start",
  },
  h1: {
    color: appColors.white,
    fontSize: 22,
    fontWeight: "600",
  },
  muted: {
    color: appColors.muted,
  },
  logoutButton: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
  },
  logoutText: {
    color: appColors.muted,
    fontSize: 13,
  },
  avatarCard: {
    backgroundColor: appColors.cardBg,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: goldAlpha(0.1),
    padding: 24,
    alignItems: "center",
  },
  avatarWrap: {
    width: 120,
    height: 120,
    borderRadius: 60,
    overflow: "hidden",
    borderWidth: 2,
    borderColor: goldAlpha(0.3),
    marginBottom: 12,
  },
  avatarImage: {
    width: "100%",
    height: "100%",
  },
  avatarInitials: {
    width: "100%",
    height: "100%",
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: goldAlpha(0.4),
  },
  avatarInitialsText: {
    fontSize: 28,
    fontWeight: "600",
    color: "#1a1a1a",
  },
  uploadButton: {
    backgroundColor: appColors.gold,
    borderRadius: 6,
    paddingHorizontal: 12,
    paddingVertical: 6,
    marginBottom: 12,
  },
  uploadButtonText: {
    color: appColors.black,
    fontSize: 12,
    fontWeight: "600",
  },
  name: {
    color: appColors.white,
    fontSize: 18,
    fontWeight: "600",
  },
  skillBadge: {
    marginTop: 12,
    backgroundColor: goldAlpha(0.2),
    borderRadius: 6,
    paddingHorizontal: 12,
    paddingVertical: 6,
  },
  skillBadgeText: {
    color: appColors.gold,
    fontSize: 12,
    fontWeight: "600",
  },
  joinedRow: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
    marginTop: 14,
  },
  infoCard: {
    backgroundColor: appColors.cardBg,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: goldAlpha(0.1),
    padding: 20,
    gap: 16,
  },
  infoHeaderRow: {
    flexDirection: "row",
    justifyContent: "space-between",
    alignItems: "center",
  },
  infoHeaderTitle: {
    flexDirection: "row",
    alignItems: "center",
    gap: 8,
  },
  infoHeaderText: {
    color: appColors.white,
    fontSize: 16,
    fontWeight: "600",
  },
  editButton: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
    backgroundColor: appColors.gold,
    borderRadius: 6,
    paddingHorizontal: 10,
    paddingVertical: 6,
  },
  editButtonText: {
    color: appColors.black,
    fontWeight: "600",
    fontSize: 12,
  },
  cancelButton: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
    borderWidth: 1,
    borderColor: appColors.danger,
    borderRadius: 6,
    paddingHorizontal: 10,
    paddingVertical: 6,
  },
  cancelButtonText: {
    color: appColors.danger,
    fontWeight: "600",
    fontSize: 12,
  },
});
