# ChatControl API (AI-Optimized Version)

## Overview

ChatControl provides a developer API that allows custom integrations such as:

- Custom chat channels (parties)
- Listening to moderation events
- Checking messages against filters and rules
- Sending messages programmatically
- Accessing player cache data

Official API source code: [https://github.com/kangarko/ChatControl/tree/master/chatcontrol-bukkit/src/main/java/org/mineacademy/chatcontrol/api](https://github.com/kangarko/ChatControl/tree/master/chatcontrol-bukkit/src/main/java/org/mineacademy/chatcontrol/api)

---

# 1. Core API Categories

## 1.1 Chat Events

Triggered during message lifecycle:

- `ChannelPreChatEvent` – Before channel message processing
- `ChannelPostChatEvent` – After channel message processing
- `PlayerMessageEvent` – When a player sends a chat message
- `PlayerPreMentionEvent` – Before mention processing
- `PlayerMentionEvent` – When a mention occurs
- `PrePrivateMessageEvent` – Before private message is sent

---

## 1.2 Channel Events

- `ChannelJoinEvent`
- `ChannelLeaveEvent`
- `ChatChannelProxyEvent`

---

## 1.3 Moderation Events

- `MuteEvent`
- `SpyEvent`
- `PreRuleMatchEvent`
- `RuleReplaceEvent`

---

## 1.4 Utility Classes

- `ChatControlAPI` – Main API entry point
- `Party` – Create custom party channels
- `SampleCustomPlaceholders` – Placeholder examples

---

# 2. Creating a Custom Party Channel

A party channel allows only players within the same logical group to see each other's messages.

## Step 1 – Add dependency in plugin.yml

```yaml
name: YourPlugin
version: 1.0
main: com.yourplugin.Main
softdepend: [ChatControl]
```

---

## Step 2 – Register Party

```java
import org.mineacademy.chatcontrol.api.Party;

@Override
public void onEnable() {
    if (Bukkit.getPluginManager().getPlugin("ChatControl") != null) {
        registerCustomParty();
    }
}

private void registerCustomParty() {
    Party.register("myplugin-claim", (receiver, sender) -> {
        // Your logic here
        return true; // Must return whether both belong to same group
    });
}
```

---

## Step 3 – Configure in ChatControl settings.yml

```yaml
Channels:
  List:
    claims:
      Format: claims-chat
      Party: myplugin-claim
```

---

# 3. Listening to Events Example

Example: Handling mute events.

```java
@EventHandler
public void onPlayerMuted(MuteEvent event) {
    if (event.isPlayerMute()) {
        if (event.isMute()) {
            // Player muted
        } else {
            // Player unmuted
        }
    }
}
```

Mute types:

- Player mute
- Channel mute
- Server mute

You may cancel with:

```java
event.setCancelled(true);
```

---

# 4. ChatControlAPI Usage

Main entry class for programmatic access.

## Check if global chat is muted

```java
boolean isMuted = ChatControlAPI.isChatMuted();
```

---

## Get player cache

```java
PlayerCache cache = ChatControlAPI.getCache(player);
```

---

## Check message against filters

```java
Checker check = ChatControlAPI.checkMessage(player, "Hello world");

if (check.isCancelled()) {
    String reason = check.getCancelReason();
}
```

---

## Check rules manually

```java
RuleCheck result = ChatControlAPI.checkRules(
    RuleType.CHAT,
    player,
    "Hello world"
);

if (result.isMatched()) {
    String ruleName = result.getMatchedRule().getName();
}
```

---

## Check newcomer status

```java
boolean newcomer = ChatControlAPI.isNewcomer(player);
```

---

## Check if channel exists

```java
boolean exists = ChatControlAPI.isChannelInstalled("global");
```

---

## Send message to channel

```java
ChatControlAPI.sendMessage(player, "global", "Hello everyone!");
```

---

# 5. AI Consumption Notes

This document is structured for:

- Code agents
- RAG pipelines
- Embedding indexing
- Static analysis

Structure:

- Clear sections
- Reduced verbosity
- No UI navigation noise
- Only relevant API surface

If needed, this can be converted into:

- JSON schema
- Class-method map
- OpenAPI-style spec
- Token-optimized reference sheet

---

End of simplified API reference.

