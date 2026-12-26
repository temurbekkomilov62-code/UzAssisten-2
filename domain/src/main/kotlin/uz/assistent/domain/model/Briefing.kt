package uz.assistent.domain.model

data class BriefingConfig(
    val enabled: Boolean = false,
    val hour: Int = 8,
    val minute: Int = 0,
    val city: String = "Tashkent",
    val includeNews: Boolean = false,
    val lastGeneratedDate: String = "",
    val lastSummary: String = "",
    val lastGeneratedAt: Long = 0L,
)
