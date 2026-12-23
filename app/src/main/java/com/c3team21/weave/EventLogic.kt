package com.c3team21.weave

import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.*

enum class Culture(val key:String,val label:String,keywords:String) {
    Books("language_literature","Language & Literature","language languages literature literary poetry poem poems book books story stories folklore folk tale tales writing"),
    Festival("festivals_traditions","Festivals and Traditions","festival festivals tradition traditions traditional ritual rituals celebration celebrations custom customs ceremony"),
    Food("food_cuisine","Food & Cuisine","food foods cuisine cuisines recipe recipes cooking dish dishes culinary delicacy"),
    Arts("art_music","Art & Music","art arts music musical dance dances painting paintings song songs craft crafts handicraft sculpture theatre theater");
    private val words=keywords.split(" ").toSet()
    companion object {
        fun parse(raw:String):Culture? {
            val parts=raw.lowercase().split(Regex("[^a-z]+"))
            return entries.find { category -> parts.any { it in category.words } }
        }
    }
}

data class Place(val lat:Double,val lon:Double) {
    fun km(other:Place):Double {
        val a=sin(Math.toRadians(lat-other.lat)/2).pow(2)+cos(Math.toRadians(lat))*cos(Math.toRadians(other.lat))*
            sin(Math.toRadians(lon-other.lon)/2).pow(2)
        return 12742*asin(sqrt(a.coerceIn(0.0,1.0)))
    }
    companion object {
        fun of(lat:Double,lon:Double)=if(lat in -90.0..90.0 && lon in -180.0..180.0) Place(lat,lon) else null
    }
}

fun defaultEventTime(now:ZonedDateTime):ZonedDateTime {
    val later=now.plusHours(1)
    val hour=later.truncatedTo(ChronoUnit.HOURS)
    return if(hour<later) hour.plusHours(1) else hour
}

fun durationMinutes(value:String):Int {
    val matches=Regex("""(\d+(?:\.\d+)?)\s*(h|m)""").findAll(value.lowercase())
    return matches.sumOf { it.groupValues[1].toDouble()*if(it.groupValues[2]=="h") 60.0 else 1.0 }.roundToInt()
}
fun String.instant()=runCatching { OffsetDateTime.parse(this).toInstant() }.getOrNull()
fun Instant.formatTime(pattern:String)=atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern))
data class TownEvent(val row:JSONObject,val going:Int=0,val likes:Int=0,val endorsements:Int=0) {
    val id=row.id
    val title=row.field("name")
    val start=row.field("date").instant()
    val minutes=durationMinutes(row.field("event_duration"))
    val date=start ?: row.field("created_at").instant() ?: Instant.EPOCH
    val point=Place.of(row.optDouble("latitude"),row.optDouble("longitude"))
    val category=Culture.parse(row.field("category"))
    val public=row.optBoolean("is_public",true)
    val address=listOf(row.field("venue"),row.field("location")).flatMap { it.split(",") }.map { it.trim() }.filter(String::isNotBlank).distinctBy { it.lowercase() }.joinToString(", ")
    val image=row.field("image_url").takeIf { it.startsWith("https://") }
    val proof=going+likes
    fun ended(now:Instant)=start?.let { !it.plusSeconds((if(minutes>0) minutes else 180)*60L).isAfter(now) } ?: false
    fun matches(filter:TownFilter):Boolean {
        filter.type?.let { type ->
            val labels=row.field("category")+","+row.field("event_tags")
            if(!labels.split(Regex("[^A-Za-z]+")).any { it.equals(type,true) || it.equals(type+"s",true) }) return false
        }
        if(filter.category!=null && category!=filter.category) return false
        if(filter.nearby && point!=null && filter.origin!=null) return filter.origin.km(point)<=50
        val text=filter.location.trim().lowercase()
        if(text.isEmpty()) return !filter.nearby
        if(row.field("venue").contains(text,true) || row.field("location").contains(text,true)) return true
        return text.any(Char::isDigit) && text.split(",").any { part ->
            val token=part.trim().split(Regex("\\s+")).filterNot { it.all(Char::isDigit) }.joinToString(" ")
            token.length>=3 && token!="india" && address.contains(token,true)
        }
    }
    fun related(other:TownEvent)=id!=other.id && other.public && (
        (category!=null && category==other.category) || listOf("created_by","organizer_id").any {
            row.field(it).isNotEmpty() && row.field(it)==other.row.field(it)
        })
}

enum class EventSort { Relevance,Date,Participants,Distance,Duration,Trending }
data class TownFilter(val sort:EventSort=EventSort.Date,val ascending:Boolean=false,
    val category:Culture?=null,val location:String="",val origin:Place?=null,val nearby:Boolean=false,val type:String?=null)

class TownIndex(private val data:Map<String,List<JSONObject>>,val now:Instant) {
    private fun counts(table:String)=data[table].orEmpty().groupingBy { it.field("event_id") }.eachCount()
    private val people=counts("attendance")
    private val likes=counts("eventLikes")
    private val seals=counts("seals")
    val events=data["InTown"].orEmpty().map { TownEvent(it,people[it.id] ?: 0,likes[it.id] ?: 0,seals[it.id] ?: 0) }
    val publicEvents=events.filter { it.public }
    private val viewer=data["viewer"]?.firstOrNull()
    private val interests=viewer?.strings("interests").orEmpty().mapNotNull(Culture::parse).toSet()
    private val engaged=(data["event_participations"].orEmpty()+data["event_likes"].orEmpty()).map { it.field("event_id") }.toSet()
    private val familiar=events.filter { it.id in engaged }.mapNotNull { it.category }.toSet()
    fun score(e:TownEvent,origin:Place?):Double {
        var score=ln(1.0+e.proof)
        if(e.category in interests) score+=5
        if(e.row.field("language").isNotBlank() && e.row.field("language")==viewer?.field("language")) score+=2
        if(origin!=null && e.point!=null) score+=3/(1+origin.km(e.point))
        e.start?.let {
            val hours=(it.epochSecond-now.epochSecond)/3600.0
            score+=if(hours>=0) 2*exp(-hours/72) else -2*(1-exp(hours/72))
        }
        return score
    }
    fun trending(origin:Place?)=publicEvents.filter {
        it.start!=null && it.start>=now && it.start<=now.plus(14,ChronoUnit.DAYS) &&
            (origin==null || (it.point!=null && origin.km(it.point)<=50))
    }.sortedByDescending { it.proof }.take(10).map { it.id }.toSet()
    fun feed(filter:TownFilter):List<TownEvent> {
        val relevant=filter.sort==EventSort.Relevance
        val direction=if(filter.ascending) 1 else -1
        val ordered=publicEvents.filter { it.matches(filter) && (!relevant || !it.ended(now)) }.sortedBy { e ->
            when(filter.sort) {
                EventSort.Relevance -> direction*score(e,filter.origin)
                EventSort.Date -> direction*e.date.epochSecond.toDouble()
                EventSort.Participants -> direction*e.going.toDouble()
                EventSort.Trending -> direction*e.proof.toDouble()
                EventSort.Duration -> -direction*e.minutes.toDouble()
                EventSort.Distance -> {
                    val distance=if(e.point!=null && filter.origin!=null) filter.origin.km(e.point)
                        else e.row.optDouble("distance").takeIf { it.isFinite() }
                    distance?.let { -direction*it } ?: Double.MAX_VALUE
                }
            }
        }
        if(!relevant || familiar.isEmpty()) return ordered
        val (known,other)=ordered.partition { it.category==null || it.category in familiar }
        val a=known.iterator()
        val b=other.iterator()
        return List(ordered.size) { i -> if(!a.hasNext() || (i%3==2 && b.hasNext())) b.next() else a.next() }
    }
    fun duplicates(name:String,point:Place):List<TownEvent> {
        fun tokens(s:String)=s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.toSet()
        val source=tokens(name)
        return publicEvents.filter { it.point!=null && point.km(it.point)<=.3 }.sortedByDescending {
            val other=tokens(it.title)
            5/(1+point.km(it.point!!))+4.0*(source intersect other).size/(source union other).size.coerceAtLeast(1)+ln(1.0+it.endorsements)
        }
    }
}
