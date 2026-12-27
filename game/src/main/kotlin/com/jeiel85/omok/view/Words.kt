package com.jeiel85.omok.view

import com.jeiel85.omok.core.Foe
import com.jeiel85.omok.core.Gear
import com.jeiel85.omok.core.Stone

/** Names and what things do, in Korean. */
object Words {
    fun name(s: Stone) = when (s) { Stone.PLAIN -> "보통 돌"; Stone.TWICE -> "잇단 돌"; Stone.BOMB -> "폭약 돌"; Stone.THIEF -> "홀림 돌"; Stone.WIND -> "바람 돌"; Stone.GOLD -> "금 돌"; Stone.FIRE -> "불 돌"; Stone.JADE -> "옥 돌"; Stone.MIRROR -> "거울 돌"; Stone.SEED -> "씨앗 돌"; Stone.RAINBOW -> "무지개 돌"; Stone.SHADOW -> "그림자 돌" }
    fun effect(s: Stone) = when (s) {
        Stone.PLAIN -> "재주는 없지만 든든해요"; Stone.TWICE -> "놓고 나서 한 알 더 둬요"; Stone.BOMB -> "위아래 양옆의 상대 돌이 터져요"; Stone.THIEF -> "둘레의 상대 돌 하나가 내 돌이 돼요"; Stone.WIND -> "둘레의 상대 돌을 한 칸 밀어내요"; Stone.GOLD -> "이 돌이 든 줄은 두 배로 때려요"
        Stone.FIRE -> "이 돌이 든 줄은 3 더 때려요"; Stone.JADE -> "이 돌이 든 줄이 되면 3 회복해요"; Stone.MIRROR -> "판의 맞은편에도 하나 놓여요"; Stone.SEED -> "상대가 두고 나면 옆에 하나 더 돋아요"; Stone.RAINBOW -> "넷만 이어도 줄이 돼요"; Stone.SHADOW -> "상대 돌 위에도 놓을 수 있어요"
    }
    fun name(f: Foe) = when (f) { Foe.RABBIT -> "토끼"; Foe.TOAD -> "두꺼비"; Foe.MAGPIE -> "까치"; Foe.TURTLE -> "거북"; Foe.DEER -> "사슴"; Foe.TIGER -> "호랑이"; Foe.FOX -> "구미호"; Foe.GOBLIN -> "도깨비"; Foe.HAETAE -> "해태"; Foe.DRAGON -> "용"; Foe.SAGE -> "산신령" }
    fun trick(f: Foe) = when (f) {
        Foe.RABBIT -> "허둥대다 자주 놓쳐요"; Foe.TOAD -> "연잎으로 길을 막아요"; Foe.MAGPIE -> "내 돌을 물어 가요"; Foe.TURTLE -> "등딱지가 3씩 막아 내요"; Foe.DEER -> "불로초를 먹고 3 회복해요"; Foe.TIGER -> "두 알씩, 가끔 세 알을 둬요"
        Foe.FOX -> "내 돌을 홀려 데려가요"; Foe.GOBLIN -> "방망이로 한 줄을 쓸어요"; Foe.HAETAE -> "돌의 재주를 번갈아 먹어요"; Foe.DRAGON -> "구름으로 판을 가려요"; Foe.SAGE -> "먼저 두고, 빈틈이 없어요"
    }
    /** What is said when the trick is played. */
    fun act(f: Foe) = when (f) { Foe.TOAD -> "연잎이오!"; Foe.MAGPIE -> "이건 내 거!"; Foe.DEER -> "불로초 냠냠"; Foe.TIGER -> "한 알 더!"; Foe.FOX -> "이리 온"; Foe.GOBLIN -> "방망이 나간다!"; Foe.HAETAE -> "재주 냠!"; Foe.DRAGON -> "구름 받아라!"; Foe.RABBIT, Foe.TURTLE, Foe.SAGE -> "" }
    fun name(g: Gear) = when (g) { Gear.ROOT -> "산삼"; Gear.MAT -> "돗자리"; Gear.INCENSE -> "향"; Gear.PACK -> "봇짐"; Gear.BOOK -> "기보"; Gear.GOURD -> "호리병" }
    fun effect(g: Gear, l: Int) = when (g) { Gear.ROOT -> "체력이 ${3 * l} 늘어요"; Gear.MAT -> "이길 때마다 $l 더 회복해요"; Gear.INCENSE -> "기운을 $l 채우고 시작해요"; Gear.PACK -> "재주 있는 돌 ${l}개를 더 들고 가요"; Gear.BOOK -> "엽전을 ${20 * l}% 더 받아요"; Gear.GOURD -> "차가 ${2 * l} 더 회복시켜요" }
}
