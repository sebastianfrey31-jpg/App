package de.cuzimlion.f1

object FootballSamples {
    /** Wie ESPN: ein beendetes, ein laufendes und ein kommendes Bayern-Spiel. */
    val scoreboard = """
{"events":[
 {"id":"1","date":"2026-11-28T14:30Z","name":"Bayern Munich at VfB Stuttgart",
  "status":{"displayClock":"90'+4'","type":{"name":"STATUS_FULL_TIME","state":"post","completed":true,"shortDetail":"FT"}},
  "competitions":[{"venue":{"fullName":"MHPArena"},
   "competitors":[
    {"homeAway":"home","score":"1","winner":false,"team":{"id":"134","displayName":"VfB Stuttgart","shortDisplayName":"Stuttgart","abbreviation":"VFB","color":"e32219","logo":"x"}},
    {"homeAway":"away","score":"3","winner":true,"team":{"id":"132","displayName":"Bayern Munich","shortDisplayName":"Bayern","abbreviation":"MUN","color":"dc052d","logo":"y"}}],
   "details":[
    {"type":{"text":"Goal"},"clock":{"displayValue":"12'"},"team":{"id":"132"},"scoringPlay":true,"athletesInvolved":[{"displayName":"Harry Kane","shortName":"H. Kane"}]},
    {"type":{"text":"Yellow Card"},"clock":{"displayValue":"30'"},"team":{"id":"134"},"yellowCard":true},
    {"type":{"text":"Penalty - Scored"},"clock":{"displayValue":"55'"},"team":{"id":"134"},"scoringPlay":true,"penaltyKick":true,"athletesInvolved":[{"displayName":"Deniz Undav"}]},
    {"type":{"text":"Own Goal"},"clock":{"displayValue":"70'"},"team":{"id":"132"},"scoringPlay":true,"ownGoal":true,"athletesInvolved":[{"displayName":"Jeff Chabot"}]},
    {"type":{"text":"Red Card"},"clock":{"displayValue":"80'"},"team":{"id":"134"},"redCard":true,"athletesInvolved":[{"displayName":"Atakan Karazor"}]},
    {"type":{"text":"Goal - Header"},"clock":{"displayValue":"88'"},"team":{"id":"132"},"scoringPlay":true,"athletesInvolved":[{"displayName":"Jamal Musiala"}]}
   ]}]},
 {"id":"2","date":"2026-12-04T19:30Z","name":"SC Paderborn 07 at Bayern Munich",
  "status":{"displayClock":"67'","type":{"name":"STATUS_SECOND_HALF","state":"in","completed":false,"shortDetail":"67'"}},
  "competitions":[{"venue":{"fullName":"Allianz Arena"},
   "competitors":[
    {"homeAway":"home","score":"2","team":{"id":"132","displayName":"Bayern Munich","shortDisplayName":"Bayern","abbreviation":"MUN","color":"dc052d"}},
    {"homeAway":"away","score":"0","team":{"id":"3307","displayName":"SC Paderborn 07","shortDisplayName":"Paderborn","abbreviation":"SCP","color":"0000dd"}}],
   "details":[]}]},
 {"id":"3","date":"2026-12-12T17:30Z","name":"Bayern Munich at Borussia Dortmund",
  "status":{"displayClock":"0'","type":{"name":"STATUS_SCHEDULED","state":"pre","completed":false,"shortDetail":"Sat"}},
  "competitions":[{"venue":{"fullName":"Signal Iduna Park"},
   "competitors":[
    {"homeAway":"home","score":{"value":0.0,"displayValue":"0"},"team":{"id":"124","displayName":"Borussia Dortmund","shortDisplayName":"Dortmund","abbreviation":"DOR","color":"fde100"}},
    {"homeAway":"away","score":{"value":0.0,"displayValue":"0"},"team":{"id":"132","displayName":"Bayern Munich","shortDisplayName":"Bayern","abbreviation":"MUN","color":"dc052d"}}]}]}
]}
""".trimIndent()

    val standings = """
{"children":[{"standings":{"entries":[
 {"team":{"id":"124","displayName":"Borussia Dortmund","shortDisplayName":"Dortmund","abbreviation":"DOR","logos":[{"href":"z"}]},
  "note":{"color":"#81D6AC","description":"Champions League"},
  "stats":[{"name":"rank","value":1},{"name":"gamesPlayed","value":13},{"name":"wins","value":9},{"name":"ties","value":3},{"name":"losses","value":1},
   {"name":"pointsFor","value":28},{"name":"pointsAgainst","value":11},{"name":"pointDifferential","value":17},{"name":"points","value":30}]},
 {"team":{"id":"132","displayName":"Bayern Munich","shortDisplayName":"Bayern","abbreviation":"MUN"},
  "note":{"color":"#81D6AC","description":"Champions League"},
  "stats":[{"name":"rank","value":2},{"name":"gamesPlayed","value":13},{"name":"wins","value":9},{"name":"ties","value":2},{"name":"losses","value":2},
   {"name":"pointsFor","value":35},{"name":"pointsAgainst","value":14},{"name":"pointDifferential","value":21},{"name":"points","value":29}]}
]}}]}
""".trimIndent()
}
