SELECT "Gin Reference" = TL.GinReference
    , "Origin Reference" = TL.OriginReference
    , "Origin Full Reference" = TL.OriginReference
    , "Trade Status" = TL.TradeAction
    , "Trade Origin" = TL.TradeOrigin
FROM tradefeed.tradeleg TL
        INNER JOIN messagestore.outboundmessage OMSG
                ON TL.id = OMSG.entityid
WHERE OMSG.entitytype = 'TradeLeg'
  AND TL.ginreference IS NOT NULL
  AND OMSG.sentat IS NOT NULL
--FILTER_CRITERIA
    {
Origin Reference = TL.OriginReference
}
