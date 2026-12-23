#!/data/data/com.termux/files/usr/bin/sh
# Fills the repository "About" box (description and topics). Run once after pushing.
gh repo edit Mr-CodeOrbitDev/CodeOrbit-AI \
  --description "Personal AI chat app for Android with free models and importable skills. Kotlin, Jetpack Compose." \
  --add-topic android --add-topic kotlin --add-topic jetpack-compose \
  --add-topic ai-chat --add-topic llm --add-topic openrouter --add-topic skills
