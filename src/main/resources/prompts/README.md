# prompts

System prompt LLM:
- `widget-system.txt`: membuat widget (jawaban JSON `{content, html, card, query}`);
- `conversation-system.txt`: percakapan biasa.

Isinya identik **byte-per-byte** dengan `WIDGET_SYSTEM_PROMPT` / `CONVERSATION_SYSTEM_PROMPT` di `domains/llm/_service.py` fin-studio Python, dan dijaga test checksum. Line ending tidak dikonversi git (`.gitattributes`: `-text`).

Mengubah prompt berarti memperbarui checksum di test.

`sql-dialect-oracle.txt` bukan salinan dari Python: isinya ditambahkan ke akhir prompt widget bila `LLM_SQL_DIALECT=oracle`, supaya `rules_sql` yang dihasilkan LLM bisa dijalankan SQL preview di Oracle (lihat [docs/configuration.md](../../../../docs/configuration.md#llm)).
