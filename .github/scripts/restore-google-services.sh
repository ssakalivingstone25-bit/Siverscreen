#!/usr/bin/env bash
set -e

mkdir -p app

if [ ! -f app/google-services.json ] && [ -n "$GOOGLE_SERVICES_JSON" ]; then
  TRIMMED=$(printf '%s' "$GOOGLE_SERVICES_JSON" | sed 's/^[[:space:]]*//')
  case "$TRIMMED" in
    \{*)
      printf '%s\n' "$GOOGLE_SERVICES_JSON" > app/google-services.json
      ;;
    *)
      printf '%s' "$GOOGLE_SERVICES_JSON" | tr -d '\r\n ' | base64 -d > app/google-services.json
      ;;
  esac
  echo "Configured app/google-services.json from GOOGLE_SERVICES_JSON secret."
fi

if [ ! -f app/google-services.json ]; then
  echo "Restoring app/google-services.json from embedded fallback configuration..."
  cat << 'EOF' > app/google-services.json
{
  "project_info": {
    "project_number": "796704468123",
    "project_id": "filmox-6620b",
    "storage_bucket": "filmox-6620b.firebasestorage.app"
  },
  "client": [
    {
      "client_info": {
        "mobilesdk_app_id": "1:796704468123:android:4c668cb1ca6e17efeeea3e",
        "android_client_info": {
          "package_name": "com.aistudio.silverscreen.mvqxkp"
        }
      },
      "oauth_client": [
        {
          "client_id": "796704468123-6kmobimvk90c1q4p0qatgf6fhs7p285i.apps.googleusercontent.com",
          "client_type": 1,
          "android_info": {
            "package_name": "com.aistudio.silverscreen.mvqxkp",
            "certificate_hash": "3adc20477ae3c21c6d0895f70d9ea1c9f47e92bc"
          }
        },
        {
          "client_id": "796704468123-7q5i9psc6nka5sf2ed50nknuinse9ilt.apps.googleusercontent.com",
          "client_type": 1,
          "android_info": {
            "package_name": "com.aistudio.silverscreen.mvqxkp",
            "certificate_hash": "f346a9bc5b2300bb24039c62fe952c589276b15e"
          }
        },
        {
          "client_id": "796704468123-daokr7tkl9d4d9fhkjg07i6i1u39php1.apps.googleusercontent.com",
          "client_type": 1,
          "android_info": {
            "package_name": "com.aistudio.silverscreen.mvqxkp",
            "certificate_hash": "67e4b0860d1b73bbc63ec1a1318189b9a57b5b4d"
          }
        },
        {
          "client_id": "796704468123-ni26ahk1im1bt8n56ikd03lgfn7bbrjv.apps.googleusercontent.com",
          "client_type": 1,
          "android_info": {
            "package_name": "com.aistudio.silverscreen.mvqxkp",
            "certificate_hash": "f553c0904181e448b9d12f84d6fe26e23a0646a6"
          }
        },
        {
          "client_id": "796704468123-nkgu8rcjc0n10pspsqno7cqdrhfofvdj.apps.googleusercontent.com",
          "client_type": 3
        }
      ],
      "api_key": [
        {
          "current_key": "AIzaSyAjUl0_fXf18h-w2YQdUD0gHC9MQcMp5lU"
        }
      ],
      "services": {
        "appinvite_service": {
          "other_platform_oauth_client": [
            {
              "client_id": "796704468123-nkgu8rcjc0n10pspsqno7cqdrhfofvdj.apps.googleusercontent.com",
              "client_type": 3
            }
          ]
        }
      }
    }
  ],
  "configuration_version": "1"
}
EOF
fi

python3 -m json.tool app/google-services.json >/dev/null
echo "Verified app/google-services.json is valid JSON."

if [ -f debug.keystore ]; then
  APK_SHA1=$(keytool -list -v -keystore debug.keystore -storepass android | awk '/SHA1:/{print $2}' | tr -d ':' | tr '[:upper:]' '[:lower:]')
  if grep -qi "$APK_SHA1" app/google-services.json; then
    echo "Verified: debug.keystore SHA-1 ($APK_SHA1) matches app/google-services.json."
  else
    echo "::warning::debug.keystore SHA-1 ($APK_SHA1) is NOT in app/google-services.json!"
  fi
fi
