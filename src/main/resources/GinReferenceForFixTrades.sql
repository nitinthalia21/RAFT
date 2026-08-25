SELECT "Gin Reference" = TL.GinReference
    , "Origin Reference" = TL.OriginReference
    , "Origin Full Reference" = TL.OriginReference
    , "Trade Status" = TL.TradeAction
FROM messagestore.outboundmessage OMSG
        INNER JOIN tradefeed.tradeleg TL
                ON TL.id = OMSG.entityid
WHERE OMSG.entitytype = 'TradeLeg'
--FILTER_CRITERIA
{
Origin Reference = TL.OriginReference
}
AND
    TL.CreatedAt >= DATEADD(day,-1, GETDATE())
AND
    TL.GinReference IS NOT NULL
