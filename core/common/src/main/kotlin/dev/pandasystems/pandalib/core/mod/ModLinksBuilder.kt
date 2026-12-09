package dev.pandasystems.pandalib.core.mod

class ModLinksBuilder {
	private var homepage: String? = null
	private var sources: String? = null
	private var issues: String? = null
	private var wiki: String? = null
	private var discord: String? = null
	private var updateUrl: String? = null
	private var licenseUrl: String? = null
	private val custom = LinkedHashMap<String, String>()

	fun homepage(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (homepage == null) homepage = clean
	}

	fun sources(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (sources == null) sources = clean
	}

	fun issues(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (issues == null) issues = clean
	}

	fun wiki(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (wiki == null) wiki = clean
	}

	fun discord(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (discord == null) discord = clean
	}

	fun updateUrl(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (updateUrl == null) updateUrl = clean
	}

	fun licenseUrl(url: String?) = apply {
		val clean = url.cleanOrNull() ?: return@apply
		if (licenseUrl == null) licenseUrl = clean
	}

	fun put(key: String, url: String?) = apply {
		val cleanKey = key.trim()
		val cleanUrl = url.cleanOrNull() ?: return@apply
		if (cleanKey.isEmpty()) return@apply

		when (cleanKey.lowercase()) {
			"homepage", "home", "website", "modurl", "displayurl" -> homepage(cleanUrl)
			"sources", "source", "sourcesurl", "sourceurl", "github", "repo", "repository" -> {
				sources(cleanUrl)
				if (cleanKey.lowercase() == "github") {
					custom.putIfAbsent(cleanKey, cleanUrl)
				}
			}
			"issues", "issuetracker", "issuetrackerurl", "issuesurl", "bugs" -> issues(cleanUrl)
			"wiki", "wikiurl", "modmenu.wiki", "docs", "documentation" -> {
				wiki(cleanUrl)
				if (cleanKey.lowercase() in setOf("docs", "documentation")) {
					custom.putIfAbsent(cleanKey, cleanUrl)
				}
			}
			"discord", "discordurl", "modmenu.discord" -> discord(cleanUrl)
			"update", "updateurl", "updatejsonurl" -> updateUrl(cleanUrl)
			"license", "licenseurl" -> licenseUrl(cleanUrl)
			else -> custom.putIfAbsent(cleanKey, cleanUrl)
		}
	}

	fun putAll(entries: Map<String, String>) = apply {
		for ((key, value) in entries) {
			put(key, value)
		}
	}

	fun build(): ModLinks {
		if (
			homepage == null &&
			sources == null &&
			issues == null &&
			wiki == null &&
			discord == null &&
			updateUrl == null &&
			licenseUrl == null &&
			custom.isEmpty()
		) {
			return ModLinks.EMPTY
		}
		return ModLinks(
			homepage = homepage,
			sources = sources,
			issues = issues,
			wiki = wiki,
			discord = discord,
			updateUrl = updateUrl,
			licenseUrl = licenseUrl,
			custom = custom.toMap(),
		)
	}

	private fun String?.cleanOrNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
