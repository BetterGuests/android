package com.betterguests.app.data

data class RegionGroup(val title: String, val stays: List<Stay>)

private val westCoast = "AK Alaska,AZ Arizona,CA California,CO Colorado,HI Hawaii,ID Idaho,MT Montana,NV Nevada,NM New Mexico,OR Oregon,UT Utah,WA Washington,WY Wyoming"

private val midwest = "IL Illinois,IN Indiana,IA Iowa,KS Kansas,MI Michigan,MN Minnesota,MO Missouri,NE Nebraska,ND North Dakota,OH Ohio,SD South Dakota,WI Wisconsin"

private val eastCoast = "AL Alabama,AR Arkansas,CT Connecticut,DE Delaware,DC District of Columbia,FL Florida,GA Georgia,KY Kentucky,LA Louisiana,ME Maine,MD Maryland,MA Massachusetts,MS Mississippi,NH New Hampshire,NJ New Jersey,NY New York,NC North Carolina,OK Oklahoma,PA Pennsylvania,RI Rhode Island,SC South Carolina,TN Tennessee,TX Texas,VT Vermont,VA Virginia,WV West Virginia"

private const val OTHER_TITLE = "More places to stay"

private val regionTitles = listOf(
    "Stays on the West Coast" to westCoast,
    "Stays in the Midwest" to midwest,
    "Stays on the East Coast" to eastCoast,
)

private val titleByState: Map<String, String> = regionTitles.flatMap { (title, states) ->
    states.split(',').flatMap { entry ->
        val code = entry.substringBefore(' ')
        val name = entry.substringAfter(' ')
        listOf(code.lowercase() to title, name.lowercase() to title)
    }
}.toMap()

fun groupByRegion(stays: List<Stay>): List<RegionGroup> =
    (regionTitles.map { it.first } + OTHER_TITLE).map { title ->
        RegionGroup(title, stays.filter { (titleByState[it.region.trim().lowercase()] ?: OTHER_TITLE) == title })
    }.filter { it.stays.isNotEmpty() }
