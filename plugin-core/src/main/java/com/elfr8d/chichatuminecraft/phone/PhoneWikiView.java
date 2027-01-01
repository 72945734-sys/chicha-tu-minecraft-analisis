package com.elfr8d.chichatuminecraft.phone;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Interactive 9-chapter in-phone Wiki (Block 7B + B4 Botany).
 * All items stay strictly inside columns 2..6 (rows 0..4) with the persistent Dock (47/49/51).
 */
final class PhoneWikiView {

    private record WikiCard(Material mat, String customId, String title, List<String> lore) {}

    private final PhoneGuiManager host;

    PhoneWikiView(PhoneGuiManager host) {
        this.host = host;
    }

    void openWikiIndex(Player p) {
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, "wiki_index");
        host.navHistory().push(p.getUniqueId(), PhoneLayoutSpec.PhoneScreen.WIKI_INDEX);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon("ctm:icon_glosario", Material.BOOK,
            "<#38BDF8><bold>Wiki Chicha tu Minecraft</bold>",
            List.of(
                "<#CBD5E1>Guía interactiva completa (Fases 1–7)",
                "<#94A3B8>Moneda oficial de roleo: <#FACC15>Soles (S/)",
                "<#4ADE80>▸ Elige un capítulo para leer sus detalles"
            )), null);

        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_RIGHT, ItemUtil.buildGuiIcon("ctm:guia_del_servidor", Material.WRITTEN_BOOK,
            "<#4ADE80><bold>Abrir Guía Web</bold>",
            List.of(
                "<#CBD5E1>Enciclopedia interactiva en navegador",
                "<#CBD5E1>con calculadoras, mapas y menús reales",
                "<#FACC15>▸ Clic para abrir (/guia)"
            )), e -> {
            host.tapSound(p);
            if (host.plugin().webGuide() != null) {
                p.closeInventory();
                host.plugin().webGuide().openPlayerGuide(p);
            }
        });

        PhoneLayoutSpec.WikiTopic[] topics = PhoneLayoutSpec.WikiTopic.values();
        int[] slots = PhoneLayoutSpec.WIKI_INDEX_TOPIC_SLOTS;
        for (int i = 0; i < topics.length && i < slots.length; i++) {
            PhoneLayoutSpec.WikiTopic topic = topics[i];
            Material mat = resolveMaterial(topic.iconMaterialName(), Material.PAPER);
            gui.set(slots[i], ItemUtil.buildGuiIcon(topic.customIconId(), mat,
                "<#FACC15><bold>" + topic.title() + "</bold>",
                List.of(
                    "<#CBD5E1>" + topic.subtitle(),
                    "<#4ADE80>▸ Clic para abrir capítulo"
                )), e -> {
                host.tapSound(p);
                openWikiTopic(p, topic);
            });
        }

        gui.set(PhoneLayoutSpec.WIKI_INDEX_TIP_SLOT, ItemUtil.buildGuiIcon(null, Material.OAK_SIGN,
            "<#8ED5FF><bold>Navegación del Celular</bold>",
            List.of(
                "<#CBD5E1>Usa <#8ED5FF>◀ Atrás <#CBD5E1>en el dock para volver aquí.",
                "<#CBD5E1>También puedes abrir el libro con <#FACC15>/glosario",
                "<#94A3B8>Vista adaptable en Ajustes o <#FACC15>/cel modo"
            )), null);

        host.presentPhoneScreen(p, gui, PhoneLayoutSpec.PhoneScreen.WIKI_INDEX);
    }

    void openWikiTopic(Player p, PhoneLayoutSpec.WikiTopic topic) {
        if (topic == null) {
            openWikiIndex(p);
            return;
        }
        String appId = "wiki_" + topic.name().toLowerCase(Locale.ROOT);
        PhoneGuiManager.PhoneHolder gui = host.createSubAppScreen(p, appId);
        host.navHistory().push(p.getUniqueId(), topic.screen());

        Material headerMat = resolveMaterial(topic.iconMaterialName(), Material.BOOK);
        gui.set(PhoneLayoutSpec.SLOT_SUB_HEADER_CENTER, ItemUtil.buildGuiIcon(topic.customIconId(), headerMat,
            "<#38BDF8><bold>" + topic.title() + "</bold>",
            List.of(
                "<#CBD5E1>" + topic.subtitle(),
                "<#94A3B8>Usa <#8ED5FF>◀ Atrás <#94A3B8>para volver al índice"
            )), null);

        List<WikiCard> cards = cardsForTopic(topic);
        int[] contentSlots = PhoneLayoutSpec.WIKI_PAGE_CONTENT_SLOTS;
        for (int i = 0; i < cards.size() && i < contentSlots.length; i++) {
            WikiCard c = cards.get(i);
            gui.set(contentSlots[i], ItemUtil.buildGuiIcon(c.customId(), c.mat(), c.title(), c.lore()), null);
        }

        host.presentPhoneScreen(p, gui, topic.screen());
    }

    private List<WikiCard> cardsForTopic(PhoneLayoutSpec.WikiTopic topic) {
        return switch (topic) {
            case PRIMEROS_PASOS -> List.of(
                new WikiCard(Material.COMPASS, "ctm:celular", "<#38BDF8><bold>El Celular (/cel)</bold>", List.of(
                    "<#CBD5E1>Abre tu teléfono con <#FACC15>/cel <#CBD5E1>o clic derecho.",
                    "<#CBD5E1>Contiene <#4ADE80>15 apps + Ajustes <#CBD5E1>y Dock inferior.",
                    "<#94A3B8>Cambia vista con <#FACC15>/cel modo angosto|ancho"
                )),
                new WikiCard(Material.PLAYER_HEAD, null, "<#FACC15><bold>Barra Superior</bold>", List.of(
                    "<#CBD5E1>Slot 2: <#FACC15>Perfil & Rango <#CBD5E1>(/rangos).",
                    "<#CBD5E1>Slot 4: <#C084FC>Crepy Bank <#CBD5E1>(saldo en S/).",
                    "<#CBD5E1>Slot 6: <#4ADE80>Buzón /recompensas <#CBD5E1>(entregas)."
                )),
                new WikiCard(Material.SHIELD, null, "<#4ADE80><bold>Protección Inicial de 4h</bold>", List.of(
                    "<#CBD5E1>Durante tus primeras <#4ADE80>4 horas <#CBD5E1>jugadas",
                    "<#CBD5E1>estás protegido contra <#F87171>World Bosses",
                    "<#94A3B8>y contra robos iniciales de Choro."
                )),
                new WikiCard(Material.BELL, null, "<#4ADE80><bold>Buzón (/recompensas)</bold>", List.of(
                    "<#CBD5E1>Tus compras P2P, retiros, pagos offline",
                    "<#CBD5E1>y premios de Ruleta llegan aquí.",
                    "<#94A3B8>Ábrelo desde la barra superior o <#FACC15>/recompensas"
                )),
                new WikiCard(Material.PAPER, null, "<#8ED5FF><bold>Comandos Esenciales</bold>", List.of(
                    "<#FACC15>/cel <#CBD5E1>· <#FACC15>/menu <#CBD5E1>· <#FACC15>/glosario",
                    "<#FACC15>/tienda <#CBD5E1>· <#FACC15>/mercado <#CBD5E1>· <#FACC15>/jobs",
                    "<#FACC15>/forja <#CBD5E1>· <#FACC15>/recetas <#CBD5E1>· <#FACC15>/ruleta",
                    "<#FACC15>/rangos <#CBD5E1>· <#FACC15>/recompensas <#CBD5E1>· <#FACC15>/hud"
                )),
                new WikiCard(Material.COMPARATOR, "ctm:app_ajustes", "<#C084FC><bold>Fondos y HUD</bold>", List.of(
                    "<#CBD5E1>Personaliza tu fondo con <#FACC15>/fondo <tema>",
                    "<#CBD5E1>o desde la app <#8ED5FF>Ajustes & Extras.",
                    "<#94A3B8>Oculta o muestra el HUD lateral con <#FACC15>/hud"
                ))
            );
            case ECONOMIA -> List.of(
                new WikiCard(Material.GOLD_INGOT, null, "<#FACC15><bold>Moneda: Soles (S/)</bold>", List.of(
                    "<#CBD5E1>Toda la economía usa <#FACC15>Soles (S/)",
                    "<#CBD5E1>como moneda ficticia de roleo.",
                    "<#94A3B8>Gana S/ con Jobs, Mercado, Bosses y Tienda."
                )),
                new WikiCard(Material.AMETHYST_SHARD, "ctm:app_crepybank", "<#C084FC><bold>Crepy Bank y Yapeo</bold>", List.of(
                    "<#CBD5E1>Consulta tu saldo en tiempo real y",
                    "<#CBD5E1>envía S/ al instante con <#4ADE80>Yapear Soles.",
                    "<#94A3B8>Incluye motivo e historial con hora Lima."
                )),
                new WikiCard(Material.EMERALD, "ctm:icon_tienda", "<#4ADE80><bold>Tienda Chicha (/tienda)</bold>", List.of(
                    "<#CBD5E1>Compra y venta con <#38BDF8>precios dinámicos:",
                    "<#CBD5E1>si todos venden un ítem, su valor baja;",
                    "<#CBD5E1>si se compra mucho, su precio sube."
                )),
                new WikiCard(Material.CLOCK, null, "<#38BDF8><bold>Recuperación 25% / 24h</bold>", List.of(
                    "<#CBD5E1>Cada <#FACC15>24 horas<#CBD5E1>, los precios alterados",
                    "<#CBD5E1>por oferta y demanda recuperan un <#4ADE80>25%",
                    "<#94A3B8>acercándose de nuevo a su precio base."
                )),
                new WikiCard(Material.BRICKS, null, "<#FB923C><bold>Rama de Construcción</bold>", List.of(
                    "<#CBD5E1>Categoría exclusiva de <#FACC15>solo compra",
                    "<#CBD5E1>para bloques y acabados de obra.",
                    "<#94A3B8>Sin ítems de granjas automáticas para",
                    "<#94A3B8>proteger el valor del trabajo manual."
                ))
            );
            case MERCADO -> List.of(
                new WikiCard(Material.CHEST, "ctm:icon_subastas", "<#FACC15><bold>Publicar (/mercado)</bold>", List.of(
                    "<#CBD5E1>Sostén el ítem en tu mano y ejecuta:",
                    "<#FACC15>/mercado vender <precio>",
                    "<#94A3B8>Se publica en el catálogo global P2P."
                )),
                new WikiCard(Material.NAME_TAG, null, "<#38BDF8><bold>Ofertas Privadas</bold>", List.of(
                    "<#CBD5E1>Envía una venta directa a un jugador:",
                    "<#FACC15>/mercado vender <precio> <jugador>",
                    "<#94A3B8>Solo ese jugador podrá verla y aceptarla.",
                    "<#4ADE80>El ícono del Celular muestra tus ofertas."
                )),
                new WikiCard(Material.ANVIL, null, "<#C084FC><bold>Editar Precio y Retirar</bold>", List.of(
                    "<#CBD5E1>Desde <#FACC15>Mis Publicaciones <#CBD5E1>en /mercado",
                    "<#CBD5E1>puedes cambiar el precio al vuelo o",
                    "<#CBD5E1>retirar el ítem de forma segura."
                )),
                new WikiCard(Material.BELL, null, "<#4ADE80><bold>Cobro y Entregas Seguras</bold>", List.of(
                    "<#CBD5E1>Si vendes estando offline o compras con",
                    "<#CBD5E1>inventario lleno, todo va a <#FACC15>/recompensas.",
                    "<#94A3B8>Cero pérdida de ítems ni duplicaciones."
                ))
            );
            case JOBS -> List.of(
                new WikiCard(Material.IRON_PICKAXE, "ctm:icon_jobs", "<#4ADE80><bold>Jobs Base (/jobs)</bold>", List.of(
                    "<#CBD5E1>Oficios con tope diario independiente:",
                    "<#CBD5E1>Minero, Leñador, Agricultor, Pescador y Cazador.",
                    "<#CBD5E1>Cada nivel suma <#FACC15>+200 S/ tope <#CBD5E1>y <#4ADE80>+10% pago",
                    "<#94A3B8>exclusivo en ese oficio (hasta 8,000 S//día)."
                )),
                new WikiCard(Material.ANVIL, null, "<#FACC15><bold>Desbloqueo: Herrero</bold>", List.of(
                    "<#CBD5E1>Requisito: <#FACC15>2 Jobs base en Nv. 3.",
                    "<#CBD5E1>Desbloquea <#4ADE80>/forja <#CBD5E1>y <#FACC15>5 Encargos Diarios",
                    "<#CBD5E1>con recompensas de <#4ADE80>1,500 a 30,000 S/.",
                    "<#94A3B8>Mejora rareza Épica y Única al subir nivel."
                )),
                new WikiCard(Material.IRON_SWORD, null, "<#F87171><bold>Clandestinos: Choro / Asesino</bold>", List.of(
                    "<#CBD5E1>Requisito: <#F87171>3 Jobs base en Nv. 3.",
                    "<#CBD5E1><bold>Choro:</bold> robos con riesgo y botín.",
                    "<#CBD5E1><bold>Asesino:</bold> contratos PvP por S/.",
                    "<#94A3B8>Respeta la protección inicial de 4h."
                )),
                new WikiCard(Material.CLOCK, null, "<#FB923C><bold>Ventana Vulnerable (20m)</bold>", List.of(
                    "<#CBD5E1>Al cometer un acto clandestino quedas",
                    "<#CBD5E1>marcado durante <#F87171>20 minutos.",
                    "<#CBD5E1>Otros jugadores pueden cazarte para",
                    "<#94A3B8>reclamar recompensa y recuperar botín."
                ))
            );
            case FORJA -> List.of(
                new WikiCard(Material.ANVIL, null, "<#FACC15><bold>Acceso: /forja y Yunque</bold>", List.of(
                    "<#CBD5E1>Usa <#FACC15>/forja <#CBD5E1>o haz <#4ADE80>Shift + Clic Der.",
                    "<#CBD5E1>sobre cualquier Yunque para abrir la Forja.",
                    "<#94A3B8>Cualquiera puede ver recetas en <#FACC15>/recetas"
                )),
                new WikiCard(Material.RAW_IRON, null, "<#38BDF8><bold>Escalera de Materiales</bold>", List.of(
                    "<#CBD5E1><bold>Early:</bold> Hierro → <#8ED5FF>Titanio",
                    "<#CBD5E1><bold>Mid:</bold> Diamante → <#38BDF8>Cobalto / Tungsteno",
                    "<#CBD5E1><bold>Late:</bold> Netherite → <#FACC15>Osmio / Iridio"
                )),
                new WikiCard(Material.EXPERIENCE_BOTTLE, null, "<#C084FC><bold>Reforja (40%) y Encantos +1</bold>", List.of(
                    "<#CBD5E1>La <#FACC15>Reforja <#CBD5E1>cuesta solo el <#4ADE80>40% <#CBD5E1>de",
                    "<#CBD5E1>materiales para buscar mejor rareza.",
                    "<#4ADE80>✔ Preserva todos los encantamientos,",
                    "<#4ADE80>incluyendo niveles sobrecargados (+1)."
                )),
                new WikiCard(Material.NETHER_STAR, null, "<#FACC15><bold>4 Rarezas RPG</bold>", List.of(
                    "<#CBD5E1>Común (1.00x) · <#38BDF8>Raro (1.06x, Nv.1)",
                    "<#C084FC>Épico (1.12x, Nv.2) · <#FACC15><bold>Único (1.20x, Nv.3)</bold>",
                    "<#94A3B8>Desde Raro aparece 1 de 14 efectos."
                )),
                new WikiCard(Material.NETHERITE_SWORD, null, "<#F87171><bold>6 Efectos de Armas</bold>", List.of(
                    "<#CBD5E1>• <#FACC15>Sanguinario:<#CBD5E1> robo de vida al golpear",
                    "<#CBD5E1>• <#FACC15>Verdugo:<#CBD5E1> +daño a objetivos heridos",
                    "<#CBD5E1>• <#FACC15>Matagigantes:<#CBD5E1> +daño a Jefes",
                    "<#CBD5E1>• <#FACC15>Filo Crítico:<#CBD5E1> +probabilidad crítica",
                    "<#CBD5E1>• <#FACC15>Pulso Arcano:<#CBD5E1> menor cooldown",
                    "<#CBD5E1>• <#FACC15>Inquebrantable:<#CBD5E1> ahorra durabilidad"
                )),
                new WikiCard(Material.NETHERITE_CHESTPLATE, null, "<#38BDF8><bold>5 Efectos de Armadura</bold>", List.of(
                    "<#CBD5E1>• <#38BDF8>Aliento Andino:<#CBD5E1> reduce Soroche",
                    "<#CBD5E1>• <#38BDF8>Baluarte:<#CBD5E1> reduce daño recibido",
                    "<#CBD5E1>• <#38BDF8>Espinas del Apu:<#CBD5E1> refleja daño",
                    "<#CBD5E1>• <#38BDF8>Paso Ligero:<#CBD5E1> +velocidad",
                    "<#CBD5E1>• <#38BDF8>Vigor:<#CBD5E1> +vida máx. (techo 30.0 HP)"
                )),
                new WikiCard(Material.NETHERITE_PICKAXE, null, "<#4ADE80><bold>3 Efectos de Herramientas</bold>", List.of(
                    "<#CBD5E1>• <#4ADE80>Veta Fértil:<#CBD5E1> drop extra al minar",
                    "<#CBD5E1>• <#4ADE80>Templado:<#CBD5E1> ahorra durabilidad al picar",
                    "<#CBD5E1>• <#4ADE80>Impulso:<#CBD5E1> Prisa breve en cadena"
                ))
            );
            case RULETA -> List.of(
                new WikiCard(Material.CLOCK, null, "<#FACC15><bold>Horario America/Lima</bold>", List.of(
                    "<#CBD5E1>Apuestas abiertas: <#4ADE80>12:00 – 21:30",
                    "<#CBD5E1>Sorteo diario en vivo: <#FACC15>22:00",
                    "<#94A3B8>Abre la app Ruleta o usa <#FACC15>/ruleta"
                )),
                new WikiCard(Material.SUNFLOWER, null, "<#4ADE80><bold>Pozo, Mínimos y Comisión</bold>", List.of(
                    "<#CBD5E1>Mínimo <#FACC15>2 participantes <#CBD5E1>y <#FACC15>S/ 500",
                    "<#CBD5E1>para ejecutar el sorteo (con premio base).",
                    "<#CBD5E1>Probabilidad <#38BDF8>proporcional <#CBD5E1>a tu apuesta.",
                    "<#94A3B8>Comisión de casa: <#FB923C>5% <#94A3B8>sobre el pozo."
                )),
                new WikiCard(Material.ENCHANTED_BOOK, null, "<#C084FC><bold>Libros Sobrecargados (+1)</bold>", List.of(
                    "<#CBD5E1>Premio especial de la Ruleta que rompe",
                    "<#CBD5E1>el límite vanilla en el <#FACC15>Yunque",
                    "<#CBD5E1>(ej. Filo VI, Protección V, Eficiencia VI).",
                    "<#4ADE80>Se conservan al Reforjar en /forja."
                )),
                new WikiCard(Material.GOLD_BLOCK, null, "<#FACC15><bold>La Tinka Chicha (/tinka)</bold>", List.of(
                    "<#CBD5E1>100% de Ender Drive, /mercado, servicios y extras.",
                    "<#CBD5E1>Activa tu boleto gratis (Símbolo + #1..30) al aportar 100 S/.",
                    "<#CBD5E1>Semana 1 vs La Casa · Semana 2 <#F87171>¡SÍ O SÍ!",
                    "<#94A3B8>1 ganador (100%). 3 días (72h) para reclamar."
                ))
            );
            case RINCONADA -> List.of(
                new WikiCard(Material.SNOWBALL, null, "<#38BDF8><bold>La Rinconada y Soroche</bold>", List.of(
                    "<#CBD5E1>Bioma andino de altura con <#38BDF8>Soroche",
                    "<#CBD5E1>(mal de altura), frío y mobs duros.",
                    "<#94A3B8>Lleva hoja de coca, abrigo o <#38BDF8>Aliento Andino."
                )),
                new WikiCard(Material.GOLD_BLOCK, null, "<#FACC15><bold>Mobs Gran Recompensa</bold>", List.of(
                    "<#CBD5E1>Mobs élite con <#FACC15>brillo dorado<#CBD5E1>, evasión",
                    "<#CBD5E1>táctica y llamada de refuerzos.",
                    "<#4ADE80>Otorgan pago directo en S/ al morir."
                )),
                new WikiCard(Material.WITHER_SKELETON_SKULL, null, "<#F87171><bold>World Bosses</bold>", List.of(
                    "<#CBD5E1>• <#FACC15>El Muki: <#CBD5E1>acecha en minas/subsuelo",
                    "<#CBD5E1>• <#4ADE80>El Tunche: <#CBD5E1>cazador nocturno",
                    "<#CBD5E1>• <#38BDF8>Amaru: <#CBD5E1>deidad andina de élite",
                    "<#94A3B8>Sueltan materiales únicos de Forja."
                )),
                new WikiCard(Material.TOTEM_OF_UNDYING, null, "<#38BDF8><bold>Amuleto Anti-Boss</bold>", List.of(
                    "<#CBD5E1>Tras superar las 4h iniciales, activa un",
                    "<#CBD5E1><#38BDF8>Amuleto Anti-Boss <#CBD5E1>para evitar que",
                    "<#CBD5E1>los World Bosses aparezcan sobre ti."
                ))
            );
            case SOCIAL -> List.of(
                new WikiCard(Material.LIME_DYE, "ctm:app_whasacarft", "<#4ADE80><bold>Whasacraft y Habla Pe</bold>", List.of(
                    "<#CBD5E1>Chat privado en vivo: <#FACC15>/whasachat <jugador>",
                    "<#CBD5E1>Escribe <#F87171>salir <#CBD5E1>en el chat para terminar.",
                    "<#94A3B8>Publica estados globales en <#FACC15>Habla Pe."
                )),
                new WikiCard(Material.FILLED_MAP, "ctm:app_ubicatepe", "<#38BDF8><bold>Ubícate P (Checkpoints)</bold>", List.of(
                    "<#CBD5E1>Guarda y consulta puntos de interés",
                    "<#CBD5E1>con <#FACC15>iconos por categoría/checkpoint.",
                    "<#94A3B8>Ideal para bases, minas y zonas de comercio."
                )),
                new WikiCard(Material.ENDER_PEARL, "ctm:app_enderdrive", "<#C084FC><bold>Ender Drive (TP y TP Inverso)</bold>", List.of(
                    "<#CBD5E1>Viaja a Warps públicos del servidor",
                    "<#CBD5E1>o envía solicitudes de TP a jugadores,",
                    "<#CBD5E1>incluyendo <#4ADE80>TP inverso <#CBD5E1>(traer a un amigo)."
                )),
                new WikiCard(Material.CRAFTING_TABLE, null, "<#FACC15><bold>Mesa de Crafteo Portátil</bold>", List.of(
                    "<#CBD5E1>Abre una mesa de trabajo desde tu Celular.",
                    "<#94A3B8>Requiere <#FACC15>Rango Nobiliario Nv. 2+ <#94A3B8>(/rangos)."
                )),
                new WikiCard(Material.FIREWORK_ROCKET, "ctm:hat_chullo", "<#F472B6><bold>Cosméticos y Partículas</bold>", List.of(
                    "<#CBD5E1>Sombreros 3D y 13 auras con compra",
                    "<#CBD5E1>híbrida <#FACC15>(S/ + Rango N1–N5).",
                    "<#CBD5E1>Respetan <#38BDF8>sigilo <#CBD5E1>y puedes ocultar las",
                    "<#94A3B8>partículas de otros con <#FACC15>/particulas."
                ))
            );
            case BOTANY -> List.of(
                new WikiCard(Material.EMERALD, null, "<#4ADE80><bold>1. Comerciante Errante</bold>", List.of(
                    "<#CBD5E1>El Comerciante Errante trae entre",
                    "<#CBD5E1><#FACC15>1 y 3 Semillas Silvestres <#CBD5E1>(12–16 Esm.).",
                    "<#CBD5E1>Nacen con <#4ADE80>1 positivo Nv.I <#CBD5E1>y <#F87171>1 bajón.",
                    "<#94A3B8>Sin firma de dueño hasta operarlas."
                )),
                new WikiCard(Material.IRON_HOE, null, "<#4ADE80><bold>2. Cultivo, Amatista y Regadera</bold>", List.of(
                    "<#CBD5E1>Cupos: <#FACC15>2×nivel <#CBD5E1>(Nv.10 = <#4ADE80>25<#CBD5E1>) · 20 min.",
                    "<#CBD5E1><#C084FC>Polvo Amatista:<#CBD5E1> avanza etapas 0→1→2.",
                    "<#CBD5E1><#38BDF8>Regadera (5/5):<#CBD5E1> florece 2→3 al instante.",
                    "<#CBD5E1><#4ADE80>Semillas:<#CBD5E1> 25% base +15%/Fortuna (hasta 3)."
                )),
                new WikiCard(Material.SUGAR, "ctm:weed_bud", "<#38BDF8><bold>3. Los 10 Positivos (El Viaje)</bold>", List.of(
                    "<#CBD5E1><#4ADE80>T1:<#CBD5E1> Suerte Pescador, Voladora, Manos Calientes.",
                    "<#CBD5E1><#38BDF8>T2:<#CBD5E1> Lluvia XP, Fortuna/Botín, Sed Sangre.",
                    "<#CBD5E1><#FACC15>T3:<#CBD5E1> Maná Desbordado, Furia Crítica, Intocable.",
                    "<#94A3B8>Duración mejorada (10–88s) y sin recorte."
                )),
                new WikiCard(Material.MILK_BUCKET, null, "<#F87171><bold>4. Bajón y Adicción</bold>", List.of(
                    "<#CBD5E1>4 porros seguidos (12 caladas) = <#F472B6>Adicción<#CBD5E1>.",
                    "<#CBD5E1>Abstinencia: <#F87171>-½ corazón / 15s <#CBD5E1>(no mata).",
                    "<#CBD5E1>7+ porros: <#EF4444>10% insta-kill<#CBD5E1>. Cura: 8m limpio",
                    "<#CBD5E1>o 40% al morir (100% por sobredosis)."
                )),
                new WikiCard(Material.BREWING_STAND, "ctm:weed_bud_dried", "<#D97706><bold>5. Secado y Compostador</bold>", List.of(
                    "<#CBD5E1>Pon el cogollo fresco <#FACC15>ARRIBA <#CBD5E1>en Soporte",
                    "<#CBD5E1>de Pociones y sale <#4ADE80>seco ABAJO<#CBD5E1>.",
                    "<#CBD5E1>Lía <#FACC15>1 Cogollo Seco + 1 Papel <#CBD5E1>→ Porro (3/3).",
                    "<#CBD5E1><#C084FC>Compostador Amatista:<#CBD5E1> 5 → 2× Polvo Amatista."
                )),
                new WikiCard(Material.NETHER_STAR, "ctm:genetics_table", "<#C084FC><bold>6. Laboratorio y Mesas Físicas</bold>", List.of(
                    "<#CBD5E1><#4ADE80>Mesa Genética <#CBD5E1>y <#FB923C>Estación de Forja",
                    "<#CBD5E1>abren el menú con clic derecho (o /cel).",
                    "<#CBD5E1>Cirugía (máx. 3/3) y <#94A3B8>Solo-Bajón <#CBD5E1>editables.",
                    "<#CBD5E1>Los <#4ADE80>cogollos <#CBD5E1>son 100% libres en /mercado."
                ))
            );
            case CLANES -> List.of(
                new WikiCard(Material.SHIELD, null, "<#38BDF8><bold>1. App de Clanes (/cel)</bold>", List.of(
                    "<#CBD5E1>Abre <#FACC15>Clanes <#CBD5E1>(slot 13) en el celular",
                    "<#CBD5E1>o usa los comandos <#FACC15>/clan <#CBD5E1>(alias /team).",
                    "<#CBD5E1>Todo es visual: crear, invitar con cabezas,",
                    "<#CBD5E1>rangos, alianzas, baneados y color."
                )),
                new WikiCard(Material.LODESTONE, "ctm:icon_parcelas", "<#4ADE80><bold>2. Parcelas Compartidas en Vivo</bold>", List.of(
                    "<#CBD5E1>Las parcelas (<#FACC15>/parcelas<#CBD5E1>) son la única",
                    "<#CBD5E1>forma de proteger terreno (10/25/50).",
                    "<#CBD5E1>Al entrar, salir o expulsar en un clan,",
                    "<#4ADE80>WorldGuard se actualiza al instante."
                )),
                new WikiCard(Material.ENDER_PEARL, null, "<#38BDF8><bold>3. Home y Anchor del Clan</bold>", List.of(
                    "<#CBD5E1><#FACC15>/clan sethome <#CBD5E1>y <#FACC15>/clan home <#CBD5E1>son solo TP",
                    "<#CBD5E1>compartido (espera 5s sin moverse).",
                    "<#F87171>Bloqueados <#CBD5E1>en combate PvP, Requisitoriado",
                    "<#CBD5E1>y dentro de La Rinconada (sin escape)."
                )),
                new WikiCard(Material.IRON_SWORD, null, "<#FACC15><bold>4. Fuego Amigo y /duelo</bold>", List.of(
                    "<#CBD5E1>Sin fuego amigo en mundo abierto, armas",
                    "<#CBD5E1>custom, hechizos, Choro, Asesino ni Ley.",
                    "<#4ADE80>/duelo <jugador> <#CBD5E1>sí funciona entre aliados",
                    "<#CBD5E1>fuera de zonas protegidas."
                ))
            );
        };
    }

    private static Material resolveMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) return fallback;
        Material m = Material.matchMaterial(name);
        return m != null ? m : fallback;
    }
}
