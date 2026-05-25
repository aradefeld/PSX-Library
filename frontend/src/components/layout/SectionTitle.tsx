export default function SectionTitle({ text1, text2, text3 }: { text1: string; text2: string; text3: string }) {
    return (
        <>
            <p className="text-center font-medium text-green-500 mt-28 px-10 py-2 rounded-full bg-black/50 border border-green-500/30 w-max mx-auto">{text1}</p>
            <h3 className="text-3xl font-semibold text-center mx-auto mt-4 text-white">{text2}</h3>
            <p className="text-slate-300 text-center mt-2 max-w-lg mx-auto">{text3}</p>
        </>
    );
}