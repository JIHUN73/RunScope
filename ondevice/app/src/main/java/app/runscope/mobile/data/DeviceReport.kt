package app.runscope.mobile.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.*

internal data class Joint(val x: Double,val y: Double)
internal data class DeviceScene(val phase: Phase, val index: Int, val sample: PoseSample,
                                val joints: List<Joint?>, val items: List<StrideCheck>) {
    val score = if (items.any { it.passed==null }) null else (items.count { it.passed==true }*100.0/3).roundToInt()
    fun json() = JSONObject().put("frame",sample.frame).put("ms",sample.ms)
        .put("stage",phase.ordinal+1).put("score",score ?: JSONObject.NULL)
        .put("checks",JSONArray(items.map {
            JSONObject().put("title",it.title).put("detail",it.detail)
                .put("state",when(it.passed) { true->"pass"; false->"review"; else->"unknown" })
        }))
}

internal data class DeviceRow(val id: String, val side: Int, val scenes: List<DeviceScene>) {
    val valid = scenes.size==4 && scenes.all { it.score!=null } &&
        scenes.zipWithNext().all { (a,b) -> a.sample.frame < b.sample.frame }
    val hits = scenes.sumOf { s -> s.items.count { it.passed==true } }
    fun json() = JSONObject().put("id",id).put("side", if(side==0) "left" else "right")
        .put("score",if(valid) round(hits*1000.0/12)/10 else JSONObject.NULL)
        .put("scenes",JSONArray(scenes.map { it.json() }))
}

private const val HEEL=0
private const val TOE=1
private const val ANKLE=2
private const val KNEE=3
private const val HIP=4

private fun flex(j: List<Joint?>, width:Int, height:Int):Double? {
    val h=j[HIP] ?: return null
    val k=j[KNEE] ?: return null
    val a=j[ANKLE] ?: return null
    val dx=(h.x-k.x)*width; val dy=(h.y-k.y)*height
    val ax=(a.x-k.x)*width; val ay=(a.y-k.y)*height
    val norm=hypot(dx,dy)*hypot(ax,ay)
    if (norm<1e-6) return null
    return 180-Math.toDegrees(acos(((ax*dx+ay*dy)/norm).coerceIn(-1.0,1.0)))
}

private fun visiblePoints(frame:PoseSample, side:Int) = List(6) { j ->
    val i=(1+side*6+j)*3
    val x=frame.raw[i];val y=frame.raw[i+1]
    if(frame.raw[i+2]>=.5 && x>=0 && x<1 && y>=0 && y<1) Joint(x,y) else null
}

private fun evaluate(phase:Phase, now:List<Joint?>, prev:List<Joint?>, dir:Double, w:Int,h:Int):List<StrideCheck> {
    fun offset(joints:List<Joint?>, a:Int,b:Int,vertical:Boolean=false):Double? {
        val j=joints[a] ?: return null
        val ref=joints[b] ?: return null
        return 100*(if(vertical) ref.y-j.y else dir*(j.x-ref.x))
    }
    fun move(a:Int,b:Int,vertical:Boolean=false):Double? {
        val current=offset(now,a,b,vertical) ?: return null
        return current-(offset(prev,a,b,vertical) ?: return null)
    }
    fun check(name:String,x:Double?,rule:String,unit:String="%",edge:Int=0,pass:(Double)->Boolean={it>0}):StrideCheck {
        if(x==null) return StrideCheck(name,"필요한 관절점 또는 비교 프레임 부족",null)
        val v=if(x!=edge.toDouble() && round(x*10)==edge*10.0) {
            if(edge==0) {
                if(x>0) "0$unit ~ +0.05$unit 사이" else "-0.05$unit ~ 0$unit 사이"
            } else "$edge$unit " + if(x>edge) "초과" else "미만"
        } else String.format(Locale.ROOT,"%+.1f",x)+unit
        return StrideCheck(name,"$v · $rule",pass(x))
    }
    return when(phase) {
        Phase.LANDING -> {
            val a=now[ANKLE]; val k=now[KNEE]
            val tilt=if(a==null || k==null || a==k) null else Math.toDegrees(atan2(abs(a.x-k.x)*w,abs(a.y-k.y)*h))
            listOf(check("정강이가 수직에 가까움",tilt,"수직에서 8° 이하","°",8){it<=8},
                check("착지 순간 무릎이 골반 앞에 위치",offset(now,KNEE,HIP),"골반 기준 앞쪽 > 0"),
                check("직전 프레임보다 뒤꿈치가 낮아짐",move(HEEL,HIP,true),"골반 기준 높이 변화 < 0"){it<0})
        }
        Phase.BRAKING -> listOf(
            check("제동 중 무릎 굽힘",flex(now,w,h),"최대 굽힘 40° 이상","°",40){it>=40},
            check("착지보다 골반이 낮아짐",move(HIP,ANKLE,true),"발목 기준 높이 변화 < 0"){it<0},
            check("착지보다 무릎이 발목 앞으로 이동",move(KNEE,ANKLE),"전방 변화 > 0"))
        Phase.PROPULSION -> listOf(
            check("발목이 골반 뒤에 위치",offset(now,ANKLE,HIP),"골반 기준 뒤쪽 < 0"){it<0},
            check("제동 장면보다 무릎이 펴짐",flex(prev,w,h)?.let { p -> flex(now,w,h)?.let {p-it} },"굽힘 감소량 > 0","°"),
            check("뒤꿈치가 발끝보다 높이 위치",offset(now,HEEL,TOE,true),"발끝 기준 높이 > 0"))
        Phase.RECOVERY -> listOf(
            check("회복 시작보다 발목이 앞으로 이동",move(ANKLE,HIP),"골반 기준 전방 변화 > 0"),
            check("회복 시작보다 무릎이 앞으로 이동",move(KNEE,HIP),"골반 기준 전방 변화 > 0"),
            check("회복 시작보다 뒤꿈치가 올라감",move(HEEL,HIP,true),"골반 기준 높이 변화 > 0"))
    }
}

internal fun makeRows(model:StrideModel, frames:List<PoseSample>, width:Int, height:Int, speed:Double,
                      tick:(Int,Int)->Unit):Pair<List<DeviceRow>,List<Cycle>> {
    if(frames.none { it.raw[0].isFinite() }) throw AnalysisFailure(AnalysisErrorCode.NO_RUNNER_DETECTED)
    val points=Array(2){ s -> frames.map { visiblePoints(it,s) } }
    if(points.none { side -> side.any { it.take(3).all { p -> p!=null } } })
        throw AnalysisFailure(AnalysisErrorCode.LOW_VISIBILITY)
    val motion=Motion(frames)
    val cycles=model.cycles(motion)
    val rows=cycles.mapIndexedNotNull { number,c ->
        tick(number,cycles.size)
        val transitions=model.transitions(motion,c,speed)
        val positions=DoubleArray(64){ i ->
            val t=if(i==63)c.duration else -.12+i*((c.duration+.12)/63)
            (c.start/30.0+t)*30
        }
        val series=points[c.side]
        val choice=IntArray(4){-1}
        val scenes=Phase.entries.mapNotNull scene@{ phase ->
            val j=phase.ordinal
            val start=positions[transitions[j]]
            val idx=if(j==0)round(start).toInt() else {
                val end=if(j==3)floor(positions.last()).toInt()+1 else ceil(positions[transitions[j+1]]).toInt()
                val range=max(0,ceil(start).toInt()) until min(end,frames.size)
                if(range.isEmpty())return@scene null
                val middle=range.first+range.count()/2
                if(j==1)range.mapNotNull { k -> flex(series[k],width,height)?.let { it to k } }
                    .maxByOrNull { it.first }?.second ?: middle else middle
            }
            if(idx !in frames.indices)return@scene null
            choice[j]=idx
            val anchor=when(j){0->idx-1; 3->ceil(start).toInt();else->choice[j-1]}
            val prev=if(anchor in 0 until idx && frames[anchor].frame<frames[idx].frame) series[anchor] else List(6){null}
            DeviceScene(phase,idx,frames[idx],series[idx],evaluate(phase,series[idx],prev,motion.direction,width,height))
        }
        if(scenes.isEmpty())null else DeviceRow("T"+(number+1).toString().padStart(3,'0'),c.side,scenes)
    }
    return rows to cycles
}

private fun JSONObject.cadence(cycles:List<Cycle>) {
    val stable=cycles.filter { it.visibility in .5..1.0 }
    fun hold(reason:String) { put("cadence_status",reason); put("cadence_intervals",0) }
    if(stable.size<4)return hold("insufficient")
    val center=stable.map { it.duration }.sorted().toDoubleArray().sample((stable.size-1)*.5)
    val kept=stable.filter { abs(it.duration-center)<=center*.12 }
    if(kept.size*3<stable.size*2)return hold("unstable")
    val means=(0..1).map { s ->
        val side=kept.filter { it.side==s }
        if(side.size<2)return hold("insufficient")
        side.map { it.duration }.average()
    }
    if(abs(means[0]-means[1])>center*.08)return hold("unstable")
    put("cadence_status","estimated")
    put("cadence_spm",round(1200.0/kept.map { it.duration }.average())/10)
    put("cadence_intervals",kept.size)
}

internal fun buildDeviceReport(rows:List<DeviceRow>, cycles:List<Cycle>, catalog:Map<Phase,Guide>,
                               image:(DeviceScene)->ByteArray):AnalysisPayload {
    val valid=rows.filter { it.valid }
    val best=valid.minWithOrNull(compareByDescending<DeviceRow>{it.hits}.thenBy { it.scenes[0].sample.ms })
        ?: throw AnalysisFailure(if(rows.any { r -> r.scenes.any { it.score==null } })
            AnalysisErrorCode.LOW_VISIBILITY else AnalysisErrorCode.NO_VALID_STRIDE)
    val review=mutableListOf<JSONObject>()
    val tips=mutableListOf<JSONObject>()
    val phases=JSONObject()
    for (s in best.scenes) {
        val guide=catalog.getValue(s.phase)
        val key=s.phase.name.lowercase(Locale.ROOT)
        for ((i,item) in s.items.withIndex()) {
            val count=valid.count { it.scenes[s.phase.ordinal].items[i].passed==false }
            review += JSONObject().put("phase",key).put("title",item.title).put("count",count)
        }
        val note=s.items.joinToString("\n") {
            (if(it.passed==true)"충족" else "확인 필요")+" · "+it.title+" ("+it.detail+")"
        }
        phases.put(key,JSONObject().put("metric","대표 보폭 체크 충족률").put("unit","%").put("value",s.score)
            .put("rating",if(s.score==100)"GOOD" else "IMPROVE").put("note",note)
            .put("frame",s.sample.frame).put("time_ms",s.sample.ms))
        val issues=s.items.filter { it.passed==false }.map { it.title }
        if(issues.isNotEmpty()){
            val clip=guide.videosFor(issues).firstOrNull()
            tips += JSONObject().put("phase",key).put("checks",JSONArray(issues)).put("title",clip?.title ?: issues.first())
                .put("description",issues.joinToString("\n"){ guide.cues.getValue(it) }).put("url",clip?.url)
        }
    }
    val side=if(best.side==0)"왼발" else "오른발"
    val summary=JSONObject().put("eligible",valid.size).put("average",round(valid.sumOf {it.hits}*1000.0/(12*valid.size))/10)
        .put("reviews",JSONArray(review.sortedByDescending { it.getInt("count") }))
    val json=JSONObject().put("schema",2).put("source","live").put("job_id",UUID.randomUUID().toString().replace("-",""))
        .put("label","$side 대표 보폭 · 판독 가능 ${valid.size}개").put("score",round(best.hits*1000.0/12)/10)
        .put("strides",rows.size).put("quality_gate",JSONObject().put("status","pass")).put("phases",phases)
        .put("stride_summary",summary).put("stride_book",JSONObject().put("best_id",best.id).put("rows",JSONArray(rows.map {it.json()})))
        .put("recommendations",JSONArray(tips.sortedByDescending { it.getJSONArray("checks").length() }))
        .apply { cadence(cycles) }.toString()
    val result=parseResult(json)
    check(result.strideBook!=null)
    val extra=mutableMapOf<String,ByteArray>()
    for(row in rows)if(row!==best)for(s in row.scenes)extra[row.id+"-"+(s.phase.ordinal+1)]=image(s)
    return AnalysisPayload(json,result,best.scenes.associate { it.phase to image(it) },remoteCleared=true,strideImages=extra)
}
