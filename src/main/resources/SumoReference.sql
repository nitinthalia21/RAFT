SELECT
    "Front Office Reference" = tl.FrontOfficeReference
    ,"Gloss Reference" = tl.GlossIntReference
FROM [Trading].[Transaction] tl
WHERE tl.parent IS NULL
and tl.SettlementAccount is not null
--FILTER_CRITERIA
{
Front Office Reference = tl.FrontOfficeReference
}
