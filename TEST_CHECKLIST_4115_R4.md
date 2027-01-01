# P-SMS 4115 (Revision 4) — Phone Test Checklist

Install the release APK over the existing 4115 build without uninstalling. Version stays 4.1.0_Cyber-Zine (4115).
Use test contacts only. Do not share backup files that contain real messages.

## Single-phone tests

1. **Update:** Install revision 4 over revision 3. Existing chats, drafts, pins and messages are still there.
2. **Options sheet:** Open Backup & restore and tap the backup button. A themed sheet titled BACK UP opens with seven ticks, all ticked: Messages (SMS/MMS), Drafts, Scheduled messages, Chat pins, archive, names & per-chat settings, Custom portraits/icons, Settings & theme, Block list.
3. **Sheet look:** Check the sheet in a dark theme pack and a light one. Background, labels, tick boxes and buttons are readable, and the title uses the zine label font.
4. **Encryption note:** The sheet has a small line: "Encryption keys are not included, because backups are not encrypted."
5. **Cancel:** Tap Cancel on the sheet. No backup file is written.
6. **Full backup:** Leave everything ticked and tap Backup now. A new backup file appears in the backup list.
7. **Partial backup:** Make another backup with only Messages ticked. It is listed separately.
8. **Sections in the file:** Copy a full backup to a computer and open it as text. It has a "sections" list naming the chosen sections, and it does not contain encryption keys or the reset phrase.
9. **Restore on the same phone:** Restore the full backup on the phone that made it. No message is duplicated, and no chat appears twice in the chat list.
10. **Restore twice:** Restore the same full backup a second time. The message count and the number of chats stay the same.
11. **Group chat:** Restore a backup that includes a group chat. Its messages go back into the existing group, not into a new group or into one-to-one chats.
12. **Drafts:** Write a draft, back up, clear the draft, then restore. The draft comes back. If you have typed a new draft in that chat, restore does not overwrite it.
13. **Scheduled messages:** Schedule a message for later, back up, delete it, then restore. It is listed once and still sends at its time. Restoring again does not add a second copy.
14. **Pins, archive, block:** Pin one chat, archive another and block a third, and give a group a custom name. Back up, undo those changes, then restore. The pin, archive, block and group name come back on the same chats.
15. **Per-chat settings:** Change notifications, vibration, ringtone or theme for one chat, back up, change them back, then restore. That chat gets its own settings back, and other chats are unchanged.
16. **Portraits:** Choose custom portraits for a contact and for a group, back up, reset them, then restore. Both portraits come back. A portrait you chose after the backup is kept.
17. **Settings & theme:** Change the theme pack and a setting such as the clipboard timer, back up, change them again, then restore. The backed-up theme and setting return.
18. **Block list:** Block a number, back up, unblock it, then restore. The number is blocked again, once.
19. **Older backup:** Restore a backup made by revision 3 or earlier. Its messages restore into the existing chats, with no duplicates, and nothing else changes.
20. **Changelog:** Settings > About > Changelog shows the 4115 revision 4 lines about choosing what to back up and about restore not duplicating messages or chats.

## Multi-phone tests

1. **Move to a second phone:** Make a full backup on phone A and copy the file to phone B, which already has some of the same chats. Restore it on phone B.
2. **No duplicate chats:** On phone B, each restored chat appears once, merged with the chat that was already there for the same numbers or group.
3. **No duplicate messages:** Messages that were already on phone B are not added again. Messages that were missing are added to the right chat.
4. **Second restore:** Restore the same file again on phone B. Nothing is added, and no chat is duplicated.
5. **Chat state on phone B:** Pins, archived chats, blocked chats, group names, per-chat notification and theme settings, spam marks and group portraits from phone A are applied to the matching chats on phone B.
6. **Settings on phone B:** Theme, settings and the block list from phone A are restored on phone B. Encryption keys are not copied, and encrypted chats on phone B keep their own keys.
7. **Partial file:** Restore a backup from phone A that only contains some sections. Only those sections are restored on phone B.
8. **Old file from another phone:** Restore a backup made on phone A by an older build. Messages merge without duplicate messages or chats.
